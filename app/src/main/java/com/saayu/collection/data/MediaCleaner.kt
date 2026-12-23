package com.saayu.collection.data

import android.content.Context
import android.database.Cursor
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption

/**
 * Finds photos in the app's own folders that nothing uses any more, and moves the ones the person picks to
 * a Trash folder. Only saree photos and courier label photos are looked at; videos, the gallery and backup
 * files are never touched. Nothing is removed for good except by [emptyTrash].
 *
 * A file is in use when its name appears anywhere in the database or the app's saved settings, so a table
 * added later protects its files without a change here. When something does not add up, nothing is offered.
 */
class MediaCleaner(
    context: Context,
    private val db: AppDatabase,
    /** True while something is still being saved, such as a share. */
    private val saving: () -> Boolean = { false },
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val app = context.applicationContext
    private val root: File = app.filesDir
    private val trashRoot = File(root, TRASH)

    /** [path] is "photos/<name>" or "parcels/<name>", also for a file that is in Trash. */
    data class Item(val path: String, val bytes: Long, val inUse: Boolean = false) {
        val isLabel: Boolean get() = path.startsWith(ParcelStore.DIR + "/")
    }

    sealed interface Scan {
        /** [recent] unused files are too new to offer. */
        data class Ok(val unused: List<Item>, val recent: Int) : Scan
        data class Blocked(val message: String) : Scan
    }

    /** [done] files were handled, [skipped] were left where they are. [message] is set when nothing was tried. */
    data class Outcome(val done: Int = 0, val skipped: Int = 0, val bytes: Long = 0, val message: String? = null)

    private class Unsafe(message: String) : Exception(message)

    suspend fun scan(): Scan = locked({ Scan.Blocked(it) }) {
        val used = db.withTransaction { references() }
        val unused = mutableListOf<Item>()
        var recent = 0
        managedFiles(root).forEach { (path, file) ->
            if (idOf(path) !in used) {
                if (now() - file.lastModified() < KEEP_RECENT_MS) recent++ else unused += Item(path, file.length())
            }
        }
        Scan.Ok(unused.sortedByDescending { it.bytes }, recent)
    }

    /** Moves the picked files to Trash, checking each one again while the database cannot change. */
    suspend fun moveToTrash(paths: Set<String>): Outcome = locked({ Outcome(message = it) }) {
        db.withTransaction {
            val used = references()
            val files = managedFiles(root).toMap()
            var done = 0
            var bytes = 0L
            paths.forEach { path ->
                val file = files[path] ?: return@forEach
                if (idOf(path) in used || now() - file.lastModified() < KEEP_RECENT_MS) return@forEach
                val size = file.length()
                if (move(file, File(trashRoot, path))) { done++; bytes += size }
            }
            Outcome(done, paths.size - done, bytes)
        }
    }

    /** What is in Trash. Reading it never fails closed: the files are only listed. */
    suspend fun trashed(): List<Item> = withContext(Dispatchers.IO) {
        val used = runCatching { db.withTransaction { references() } }.getOrDefault(emptySet())
        runCatching { managedFiles(trashRoot) }.getOrDefault(emptyList())
            .map { (path, file) -> Item(path, file.length(), idOf(path) in used) }.sortedByDescending { it.bytes }
    }

    fun trashBytes(): Long = runCatching { managedFiles(trashRoot).sumOf { it.second.length() } }.getOrDefault(0L)

    /** Puts files back where they were. A different file of the same name is never overwritten. */
    suspend fun restore(paths: Set<String>): Outcome = locked({ Outcome(message = it) }, checkRestore = false) {
        var done = 0
        var bytes = 0L
        val files = managedFiles(trashRoot).toMap()
        paths.forEach { path ->
            val file = files[path] ?: return@forEach
            val size = file.length()
            if (putBack(path, file)) { done++; bytes += size }
        }
        Outcome(done, paths.size - done, bytes)
    }

    /**
     * Removes the listed files in Trash for good. One that is in use again is put back instead.
     * Only the files the person was shown are passed in.
     */
    suspend fun emptyTrash(paths: Set<String>): Outcome = locked({ Outcome(message = it) }) {
        db.withTransaction {
            val used = references()
            val files = managedFiles(trashRoot).toMap()
            var done = 0
            var bytes = 0L
            paths.forEach { path ->
                val file = files[path] ?: return@forEach
                if (idOf(path) in used) {
                    putBack(path, file)
                } else {
                    val size = file.length()
                    if (file.delete()) { done++; bytes += size }
                }
            }
            Outcome(done, paths.size - done, bytes)
        }
    }

    private fun putBack(path: String, file: File): Boolean {
        val target = File(root, path)
        if (target.exists()) {
            // The same photo is already back (an older backup was restored): the spare copy can go.
            return target.isFile && target.readBytes().contentEquals(file.readBytes()) && file.delete()
        }
        return move(file, target)
    }

    private fun move(from: File, to: File): Boolean = runCatching {
        to.parentFile?.mkdirs()
        if (to.exists()) return false
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE)
        true
    }.getOrDefault(false)

    /** Files this app made, directly in the two folders. Links, folders and other names are left alone. */
    private fun managedFiles(base: File): List<Pair<String, File>> = listOf(PhotoStore.DIR, ParcelStore.DIR).flatMap { dir ->
        val folder = File(base, dir)
        if (!folder.exists()) return@flatMap emptyList()
        if (Files.isSymbolicLink(folder.toPath())) throw Unsafe("The photo folder is not where it should be.")
        val list = folder.listFiles() ?: throw Unsafe("The photo folder could not be read.")
        list.filter { Files.isRegularFile(it.toPath(), LinkOption.NOFOLLOW_LINKS) }
            .map { "$dir/${it.name}" to it }
            .filter { MANAGED.matches(it.first) }
    }

    private fun idOf(path: String) = ID.find(path)!!.value.lowercase()

    /** The id of every file that is named anywhere. Throws when the answer cannot be trusted. */
    private fun references(): Set<String> {
        val sql = db.openHelper.writableDatabase
        sql.query("PRAGMA quick_check").use { if (!it.moveToFirst() || it.getString(0) != "ok") throw Unsafe("The database did not pass its check.") }
        val tables = sql.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'").use { c ->
            generateSequence { if (c.moveToNext()) c.getString(0) else null }.toList()
        }
        val used = mutableSetOf<String>()
        tables.forEach { table ->
            sql.query("SELECT * FROM `$table`").use { c ->
                while (c.moveToNext()) {
                    for (i in 0 until c.columnCount) {
                        if (c.getType(i) != Cursor.FIELD_TYPE_STRING) continue
                        ID.findAll(c.getString(i)).forEach { used += it.value.lowercase() }
                    }
                }
            }
        }
        val prefs = File(app.dataDir, "shared_prefs")
        if (prefs.exists()) {
            (prefs.listFiles() ?: throw Unsafe("The app settings could not be read.")).filter { it.isFile }
                .forEach { f -> ID.findAll(f.readText()).forEach { used += it.value.lowercase() } }
        }

        // The stored paths must look like the files here, and at least some of them must be there.
        val stored = mutableListOf<String>()
        listOf(
            "SELECT filePath FROM saree_photo", "SELECT filePath FROM parcel_photo",
            "SELECT filePath FROM inbox_item WHERE type = 'PHOTO' AND filePath != ''",
            "SELECT photoPath FROM saree_color WHERE photoPath != ''",
        ).forEach { query -> sql.query(query).use { c -> while (c.moveToNext()) stored += c.getString(0) } }
        if (stored.any { !MANAGED.matches(it) }) throw Unsafe("A saved photo has a location this screen does not understand.")
        if (stored.isNotEmpty() && stored.none { File(root, it).isFile }) throw Unsafe("None of the saved photos can be found.")
        if (stored.isEmpty() && managedFiles(root).isNotEmpty()) throw Unsafe("No saree or parcel has a photo, so it is not safe to tell what is unused.")
        return used
    }

    private suspend fun <T> locked(blocked: (String) -> T, checkRestore: Boolean = true, block: suspend () -> T): T = withContext(Dispatchers.IO) {
        if (!lock.tryLock()) return@withContext blocked("A backup or restore is running. Try again when it has finished.")
        try {
            when {
                checkRestore && File(root, RESTORE_MARKER).exists() ->
                    blocked("The last restore did not finish. Restore a backup again before cleaning up.")
                saving() -> blocked("Something is still being saved. Try again in a moment.")
                else -> block()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Unsafe) {
            blocked("${e.message} Nothing was changed.")
        } catch (e: Exception) {
            blocked("The photos could not be checked. Nothing was changed.")
        } finally {
            lock.unlock()
        }
    }

    companion object {
        const val TRASH = "media_trash"
        /** Present while a restore replaces the database and photos; it stays when the restore did not finish. */
        const val RESTORE_MARKER = "restore_unfinished"
        /** A new file may belong to a form that is not saved yet. */
        const val KEEP_RECENT_MS = 7L * 24 * 60 * 60 * 1000

        /** Held by clean-up, backup and restore, so none of them sees the other's half-done work. */
        val lock = Mutex()

        private const val UUID_PATTERN = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"
        private val ID = Regex(UUID_PATTERN)
        private val MANAGED = Regex("(photos/$UUID_PATTERN\\.jpg|parcels/$UUID_PATTERN\\.(jpg|png|webp|heic))")
    }
}
