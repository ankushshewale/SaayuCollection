package com.saayu.collection.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Replaces the database, media folders and settings by the prepared ones, or puts the previous ones back. It only
 * renames files, keeps a journal on disk and can be run again after being stopped at any point. It must run before
 * anything has opened the database.
 *
 * Folder [work] holds `journal.json`, `new/` (the prepared data) and `previous/` (what was there before).
 */
class RestoreSwap(
    private val filesDir: File,
    private val dbFile: File,
    /** True if the database file passes its own check. */
    private val checkDb: (File) -> Boolean,
    private val applySettings: (String) -> Unit,
    /** Tests stop the work here to imitate a crash or a full phone. */
    private val step: (String) -> Unit = {},
) {
    val work = File(filesDir, WORK)
    val newDir = File(work, "new")
    val previousDir = File(work, "previous")
    private val journalFile = File(work, "journal.json")

    enum class State { READY, SWAPPING, VERIFIED, BROKEN }

    data class Journal(
        val state: State,
        /** The things that existed before the swap. */
        val had: Set<String>,
        val previous: Map<String, Digest>,
        val incoming: Map<String, Digest>,
        val settingsBefore: String,
        /** Null when the settings are not to be restored. */
        val settingsAfter: String?,
        val safety: String,
        val reason: String = "",
    )

    fun journal(): Journal? {
        if (!journalFile.exists()) return null
        val o = JSONObject(journalFile.readText())
        fun digests(key: String) = o.getJSONObject(key).let { m ->
            m.keys().asSequence().associateWith { m.getJSONArray(it).let { a -> Digest(a.getLong(0), a.getString(1)) } }
        }
        val had = o.getJSONArray("had")
        return Journal(
            State.valueOf(o.getString("state")), List(had.length()) { had.getString(it) }.toSet(), digests("previous"), digests("incoming"),
            o.getString("settingsBefore"), if (o.isNull("settingsAfter")) null else o.getString("settingsAfter"),
            o.getString("safety"), o.optString("reason"),
        )
    }

    private fun save(j: Journal) {
        fun digests(m: Map<String, Digest>) = JSONObject().also { o -> m.forEach { (k, d) -> o.put(k, JSONArray().put(d.size).put(d.sha256)) } }
        val o = JSONObject().put("state", j.state.name).put("had", JSONArray(j.had.toList())).put("previous", digests(j.previous))
            .put("incoming", digests(j.incoming)).put("settingsBefore", j.settingsBefore).put("settingsAfter", j.settingsAfter ?: JSONObject.NULL)
            .put("safety", j.safety).put("reason", j.reason)
        work.mkdirs()
        val tmp = File(work, "journal.tmp")
        FileOutputStream(tmp).use {
            it.write(o.toString().toByteArray())
            it.fd.sync()
        }
        check(tmp.renameTo(journalFile)) { "The restore journal could not be saved" }
    }

    private fun live(item: String): File = if (item.startsWith(BackupZip.DB_ENTRY)) File(dbFile.path + item.removePrefix(BackupZip.DB_ENTRY)) else File(filesDir, item)

    private fun move(from: File, to: File) {
        to.parentFile?.mkdirs()
        check(from.renameTo(to)) { "${from.name} could not be moved" }
    }

    /** Records that the prepared data in [newDir] is to replace what is here now. Nothing is moved yet. */
    fun ready(previous: Map<String, Digest>, incoming: Map<String, Digest>, settingsBefore: String, settingsAfter: String?, safety: String) {
        previousDir.deleteRecursively()
        save(Journal(State.READY, ITEMS.filter { live(it).exists() }.toSet(), previous, incoming, settingsBefore, settingsAfter, safety))
    }

    /** True if the database and media here are exactly the files listed. */
    fun matches(files: Map<String, Digest>): Boolean {
        val expected = files.filterKeys { it == BackupZip.DB_ENTRY || it.substringBefore('/') in BackupZip.MEDIA_DIRS }
        val there = mutableSetOf<String>()
        if (dbFile.exists()) there += BackupZip.DB_ENTRY
        BackupZip.MEDIA_DIRS.forEach { dir -> File(filesDir, dir).listFiles()?.filter { it.isFile }?.forEach { there += "$dir/${it.name}" } }
        if (there != expected.keys) return false
        return expected.all { (path, digest) -> Digest.of(if (path == BackupZip.DB_ENTRY) dbFile else File(filesDir, path)) == digest }
    }

    /** Swaps in the prepared data and checks it. Throws on any trouble; [rollBack] then puts the previous data back. */
    fun swap() {
        var j = checkNotNull(journal()) { "No restore is prepared" }
        check(j.state == State.READY) { "The restore is not ready" }
        j = j.copy(state = State.SWAPPING)
        save(j)
        step("journal")
        ITEMS.forEach { item ->
            val now = live(item)
            if (now.exists()) move(now, File(previousDir, item))
            step("aside:$item")
            val next = File(newDir, item)
            if (next.exists()) move(next, now)
            step("in:$item")
        }
        j.settingsAfter?.let(applySettings)
        step("settings")
        check(matches(j.incoming)) { "The restored files do not match the backup" }
        check(checkDb(dbFile)) { "The restored database did not pass its check" }
        // Opening a database can leave side files; they are not part of the data.
        step("verified")
        save(j.copy(state = State.VERIFIED))
    }

    /**
     * Puts the previous data back and proves it is all there. True on success (the journal is removed); false leaves
     * everything on disk, marked broken. Safe to call again.
     */
    fun rollBack(reason: String): Boolean {
        val j = journal() ?: return true
        return try {
            if (j.state != State.READY) {
                ITEMS.reversed().forEach { item ->
                    val before = File(previousDir, item)
                    val now = live(item)
                    if (item !in j.had) {
                        now.deleteRecursively()
                    } else if (before.exists()) {
                        now.deleteRecursively()
                        move(before, now)
                    }
                    step("back:$item")
                }
                applySettings(j.settingsBefore)
                // A side file made by checking the restored database must not stay with the old one.
                listOf("-wal", "-shm").filter { BackupZip.DB_ENTRY + it !in j.had }.forEach { File(dbFile.path + it).delete() }
                check(matches(j.previous)) { "The previous data is not complete" }
            }
            clear()
            true
        } catch (e: Exception) {
            runCatching { save(j.copy(state = State.BROKEN, reason = reason)) }
            false
        }
    }

    /** Forgets the restore and removes the prepared and previous copies. */
    fun clear() {
        journalFile.delete()
        work.deleteRecursively()
    }

    companion object {
        const val WORK = "restore_work"
        val ITEMS = listOf(BackupZip.DB_ENTRY, BackupZip.DB_ENTRY + "-wal", BackupZip.DB_ENTRY + "-shm") + BackupZip.MEDIA_DIRS
    }
}
