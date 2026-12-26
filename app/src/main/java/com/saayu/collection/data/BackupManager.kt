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

    class Result(val error: String?, val record: BackupRecord? = null)

    private fun count(table: String): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { if (it.moveToFirst()) it.getInt(0) else 0 }

    /**
     * Writes the backup to [target], protected when a [password] is given. A protected file is read back in full
     * before it counts. On success the result carries a record of what was saved.
     */
    suspend fun backup(target: Uri, password: String? = null): Result = MediaCleaner.lock.withLock { writeBackup(target, password) }

    private suspend fun writeBackup(target: Uri, password: String?): Result = withContext(Dispatchers.IO) {
        try {
            // Fold the write-ahead log into the main database file first.
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
            val out = context.contentResolver.openOutputStream(target, "wt") ?: return@withContext Result("Could not write the file")
            val withVideos = settings.backupIncludeVideos.value
            if (password == null) out.use { write(it, withVideos) }
            else {
                out.use { file -> BackupCrypto.protect(file, password).use { write(it, withVideos) } }
                readBack(target, password)?.let { return@withContext Result(it) }
            }
            // Remember the file so the history can restore it later, if the system allows it.
            try {
                context.contentResolver.takePersistableUriPermission(
                    target, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            } catch (_: Exception) {
            }
            var name = target.lastPathSegment.orEmpty().substringAfterLast('/')
            var size = 0L
            context.contentResolver.query(target, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst()) {
                    it.getString(0)?.let { n -> name = n }
                    size = it.getLong(1)
                }
            }
            Result(
                null,
                BackupRecord(
                    System.currentTimeMillis(), name, target.toString(), size,
                    count("saree"), count("saree_photo"), count("wholesaler"), count("customer"), count("orders"), count("payment"),
                    if (withVideos) count("saree_video") else 0,
                    count("parcel_photo"),
                ),
            )
        } catch (e: Exception) {
            Result("Backup failed: ${e.message ?: "unknown error"}")
        }
    }

    private fun readBack(target: Uri, password: String): String? = try {
        val source = context.contentResolver.openInputStream(target) ?: error("the file could not be opened")
        val back = source.buffered().use { BackupZip.read(BackupCrypto.open(it, password), null) }
        back.damage()?.let { "Backup failed: $it" }
    } catch (e: Exception) {
        "Backup failed: the protected file could not be read back. Your data is unchanged."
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

    private fun write(out: java.io.OutputStream, withVideos: Boolean) {
        // Named files that are not there are listed, so a later restore does not take them for damage.
        val missing = RestoreData.references { db.openHelper.writableDatabase.query(it) }.keys
            .filter { (withVideos || !it.startsWith(VideoStore.DIR + "/")) && !File(context.filesDir, it).exists() }
        BackupZip.write(
            out, dbFile, photosDir, thumbsDir, if (withVideos) videosDir else null, parcelsDir,
            BackupSettings.export(context.getSharedPreferences("settings", Context.MODE_PRIVATE)), missing.sorted(),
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
        const val DB_VERSION = 17
    }
}
