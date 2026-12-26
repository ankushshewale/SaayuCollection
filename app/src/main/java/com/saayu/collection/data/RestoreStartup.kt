package com.saayu.collection.data

import android.content.Context
import java.io.File

/** What became of a restore, to tell the person once. */
data class RestoreReport(val kind: Kind, val message: String) {
    enum class Kind { DONE, PUT_BACK, PREVIOUS_KEPT }
}

/**
 * Runs at app start, before anything opens the database: carries out a prepared restore, or puts the previous data
 * back if one was cut off or failed.
 */
object RestoreStartup {
    enum class Outcome { NOTHING, RESTORED, PUT_BACK, BROKEN }

    fun swap(context: Context, step: (String) -> Unit = {}) = RestoreSwap(
        context.filesDir, context.getDatabasePath(BackupManager.DB_NAME), RestoreData::check,
        { BackupSettings.apply(context.getSharedPreferences("settings", Context.MODE_PRIVATE), it) }, step,
    )

    fun run(context: Context, step: (String) -> Unit = {}): Outcome {
        val swap = swap(context, step)
        val journal = try {
            swap.journal()
        } catch (e: Exception) {
            return Outcome.BROKEN
        }
        if (journal == null) {
            // Left from a restore that was looked at and not carried out.
            swap.work.deleteRecursively()
            return Outcome.NOTHING
        }
        return when (journal.state) {
            RestoreSwap.State.READY -> {
                if (File(context.getDatabasePath(BackupManager.DB_NAME).path + "-wal").length() > 0 || !swap.matches(journal.previous)) {
                    swap.clear()
                    finishMarker(context)
                    report(context, RestoreReport.Kind.PUT_BACK, "Restore stopped: the data changed after the safety backup. Nothing was replaced.")
                    Outcome.PUT_BACK
                } else {
                    try {
                        swap.swap()
                        finishMarker(context)
                        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().remove("current_wholesaler").commit()
                        report(context, RestoreReport.Kind.DONE, "Backup restored.")
                        Outcome.RESTORED
                    } catch (e: Exception) {
                        putBack(context, swap, e.message ?: "unknown error")
                    }
                }
            }
            RestoreSwap.State.SWAPPING -> putBack(context, swap, "the app stopped in the middle")
            RestoreSwap.State.BROKEN -> putBack(context, swap, journal.reason)
            RestoreSwap.State.VERIFIED -> {
                finishMarker(context)
                Outcome.RESTORED
            }
        }
    }

    private fun putBack(context: Context, swap: RestoreSwap, reason: String): Outcome =
        if (swap.rollBack(reason)) {
            finishMarker(context)
            report(context, RestoreReport.Kind.PUT_BACK, "Restore did not finish. Your previous data was put back and checked. Reason: $reason")
            Outcome.PUT_BACK
        } else Outcome.BROKEN

    private fun finishMarker(context: Context) {
        File(context.filesDir, MediaCleaner.RESTORE_MARKER).delete()
    }

    /**
     * After a successful restore: the previous data is removed only if the safety backup can still be read and holds
     * the same content. Otherwise it is kept, and said so. Slow, so not on the main thread.
     */
    fun finish(context: Context) {
        val swap = swap(context)
        val journal = swap.journal()?.takeIf { it.state == RestoreSwap.State.VERIFIED } ?: return
        val good = runCatching {
            val back = SafetyTarget.open(context, journal.safety).read().use { BackupZip.read(it, null) }
            back.damage() == null && back.files.filterKeys { it == BackupZip.DB_ENTRY || '/' in it } == journal.previous
        }.getOrDefault(false)
        if (!good) {
            val kept = File(context.filesDir, "$KEPT/${System.currentTimeMillis()}")
            kept.parentFile?.mkdirs()
            if (!swap.previousDir.renameTo(kept)) return
            report(context, RestoreReport.Kind.PREVIOUS_KEPT, "Backup restored. The safety backup could not be read again, so a copy of your previous data is still kept on this phone.")
        }
        swap.clear()
    }

    private fun report(context: Context, kind: RestoreReport.Kind, message: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("kind", kind.name).putString("message", message).commit()
    }

    fun report(context: Context): RestoreReport? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val kind = p.getString("kind", null) ?: return null
        return RestoreReport(RestoreReport.Kind.valueOf(kind), p.getString("message", "").orEmpty())
    }

    fun reportSeen(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    const val KEPT = "restore_kept"
    private const val PREFS = "restore_report"
}
