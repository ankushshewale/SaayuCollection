package com.saayu.collection.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Manual backup to one file (Drive or phone storage, chosen by the file picker). Restoring is [RestoreManager]. */
class BackupManager(private val context: Context, private val db: AppDatabase, private val settings: SettingsStore) {
    private val dbFile: File get() = context.getDatabasePath(DB_NAME)
    private val photosDir: File get() = File(context.filesDir, PhotoStore.DIR)
    private val videosDir: File get() = File(context.filesDir, VideoStore.DIR)
    private val thumbsDir: File get() = File(context.filesDir, VideoStore.THUMB_DIR)
    private val parcelsDir: File get() = File(context.filesDir, ParcelStore.DIR)

    /** [step] says where a failure happened; a file that failed its check comes with a [record] saying so. */
    class Result(val error: String?, val record: BackupRecord? = null, val step: Step? = null)

    enum class Step { WRITING, CHECKING }

    private fun count(table: String): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { if (it.moveToFirst()) it.getInt(0) else 0 }

    /**
     * Writes the backup to [target], protected when a [password] is given, then reads the whole file back. Only a
     * file that passes counts. [progress] is told the step, the files done and the files in all.
     */
    suspend fun backup(target: Uri, password: String? = null, progress: (Step, Int, Int) -> Unit = { _, _, _ -> }): Result =
        MediaCleaner.lock.withLock { writeBackup(target, password, progress) }

    private suspend fun writeBackup(target: Uri, password: String?, progress: (Step, Int, Int) -> Unit): Result = withContext(Dispatchers.IO) {
        val withVideos = settings.backupIncludeVideos.value
        val manifest: Manifest
        val total: Int
        try {
            // Fold the write-ahead log into the main database file first.
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
            total = 3 + listOfNotNull(photosDir, thumbsDir, parcelsDir, videosDir.takeIf { withVideos }).sumOf { d -> d.listFiles()?.count { it.isFile } ?: 0 }
            progress(Step.WRITING, 0, total)
            val out = context.contentResolver.openOutputStream(target, "wt") ?: return@withContext Result("Could not write the file", step = Step.WRITING)
            val done = { n: Int -> progress(Step.WRITING, n, total) }
            manifest = out.use { file ->
                if (password == null) write(file, withVideos, done)
                else BackupCrypto.protect(file, password).use { write(it, withVideos, done) }
            }
        } catch (e: Exception) {
            val why = e.message.orEmpty()
            return@withContext Result(if ("ENOSPC" in why || "space" in why) "Not enough free space." else why.ifBlank { "The file could not be written." }, step = Step.WRITING)
        }
        // Remember the file so the history can read and restore it later, if the system allows it.
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                target, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        var name = target.lastPathSegment.orEmpty().substringAfterLast('/')
        runCatching {
            context.contentResolver.query(target, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0)?.let { n -> name = n }
            }
        }
        // Measured the same way the later checks measure it.
        val stat = DocumentBackupFiles(context).stat(target.toString())
        val size = stat?.size ?: 0L
        val modified = stat?.modified ?: 0L
        val record = BackupRecord(
            System.currentTimeMillis(), name, target.toString(), size,
            count("saree"), count("saree_photo"), count("wholesaler"), count("customer"), count("orders"), count("payment"),
            manifest.files.keys.count { it.startsWith(BackupZip.VIDEOS_DIR + "/") }, count("parcel_photo"),
            protected = password != null, modified = modified,
        )
        try {
            progress(Step.CHECKING, 0, total)
            val source = context.contentResolver.openInputStream(target) ?: throw BackupProblem("The file could not be opened.")
            val v = BackupVerifier.verify(source, password, File(context.cacheDir, "verify")) { progress(Step.CHECKING, it, total) }
            if (v.media != manifest.files.filterKeys { '/' in it }) throw BackupProblem("The file does not hold what was written.")
            Result(null, record.copy(verifiedAt = System.currentTimeMillis(), sha256 = v.sha256, media = v.media))
        } catch (e: Exception) {
            val why = (e as? BackupProblem)?.message ?: "The file did not read back correctly."
            Result(why, record.copy(failed = why), Step.CHECKING)
        }
    }

    /** Writes the backup zip to [file] (for the laptop view to download in parts). Returns an error message, or null on success. */
    suspend fun backupToFile(file: File): String? = MediaCleaner.lock.withLock { writeBackupFile(file) }

    private suspend fun writeBackupFile(file: File): String? = withContext(Dispatchers.IO) {
        try {
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
            file.outputStream().use { write(it, settings.backupIncludeVideos.value) }
            null
        } catch (e: Exception) {
            file.delete()
            "Backup failed: ${e.message ?: "unknown error"}"
        }
    }

    private fun write(out: java.io.OutputStream, withVideos: Boolean, onEntry: (Int) -> Unit = {}): Manifest {
        // Named files that are not there are listed, so a later restore does not take them for damage.
        val missing = RestoreData.references({ db.openHelper.writableDatabase.query(it) }).keys
            .filter { (withVideos || !it.startsWith(VideoStore.DIR + "/")) && !File(context.filesDir, it).exists() }
        return BackupZip.write(
            out, dbFile, photosDir, thumbsDir, if (withVideos) videosDir else null, parcelsDir,
            BackupSettings.export(context.getSharedPreferences("settings", Context.MODE_PRIVATE)), missing.sorted(), onEntry = onEntry,
        )
    }

    /** True if the file at [uri] can still be opened. */
    suspend fun canRead(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { true } ?: false
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        const val DB_NAME = "saayu.db"
        const val DB_VERSION = 18
    }
}
