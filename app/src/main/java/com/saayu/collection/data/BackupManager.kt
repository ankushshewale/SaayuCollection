package com.saayu.collection.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Manual backup to one file (Drive or phone storage, chosen by the file picker) and restore from it. */
class BackupManager(private val context: Context, private val db: AppDatabase, private val settings: SettingsStore) {
    private val dbFile: File get() = context.getDatabasePath(DB_NAME)
    private val photosDir: File get() = File(context.filesDir, PhotoStore.DIR)
    private val videosDir: File get() = File(context.filesDir, VideoStore.DIR)
    private val thumbsDir: File get() = File(context.filesDir, VideoStore.THUMB_DIR)
    private val parcelsDir: File get() = File(context.filesDir, ParcelStore.DIR)

    class Result(val error: String?, val record: BackupRecord? = null)

    private fun count(table: String): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { if (it.moveToFirst()) it.getInt(0) else 0 }

    /** Writes the backup to [target]. On success the result carries a record of what was saved. */
    suspend fun backup(target: Uri): Result = MediaCleaner.lock.withLock { writeBackup(target) }

    private suspend fun writeBackup(target: Uri): Result = withContext(Dispatchers.IO) {
        try {
            // Fold the write-ahead log into the main database file first.
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
            val out = context.contentResolver.openOutputStream(target, "wt") ?: return@withContext Result("Could not write the file")
            val withVideos = settings.backupIncludeVideos.value
            BackupZip.write(out, dbFile, photosDir, thumbsDir, if (withVideos) videosDir else null, parcelsDir)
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

    /** Writes the backup zip to [file] (for the laptop view to download in parts). Returns an error message, or null on success. */
    suspend fun backupToFile(file: File): String? = MediaCleaner.lock.withLock { writeBackupFile(file) }

    private suspend fun writeBackupFile(file: File): String? = withContext(Dispatchers.IO) {
        try {
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
            file.outputStream().use { BackupZip.write(it, dbFile, photosDir, thumbsDir, if (settings.backupIncludeVideos.value) videosDir else null, parcelsDir) }
            null
        } catch (e: Exception) {
            file.delete()
            "Backup failed: ${e.message ?: "unknown error"}"
        }
    }

    /** Restores from a zip file already on the phone (the laptop view uploads it in parts). Same result as [restore]. */
    suspend fun restoreFile(file: File): String? = restoreFrom { file.inputStream() }

    /** True if the file at [uri] can still be opened. */
    suspend fun canRead(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { true } ?: false
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Replaces everything in the app with the contents of the backup at [source].
     * Returns an error message, or null on success; the app must then be restarted.
     */
    suspend fun restore(source: Uri): String? = restoreFrom { context.contentResolver.openInputStream(source) }

    private suspend fun restoreFrom(open: () -> java.io.InputStream?): String? = MediaCleaner.lock.withLock { replaceWith(open) }

    private suspend fun replaceWith(open: () -> java.io.InputStream?): String? = withContext(Dispatchers.IO) {
        val tmp = File(context.cacheDir, "restore")
        try {
            tmp.deleteRecursively()
            tmp.mkdirs()
            val input = open() ?: return@withContext "Could not read the file"
            input.use { BackupZip.extract(it, tmp) }
            val newDb = File(tmp, BackupZip.DB_ENTRY)
            if (!newDb.exists()) return@withContext "This is not a Saayu's Collection backup"
            val version = try {
                SQLiteDatabase.openDatabase(newDb.path, null, SQLiteDatabase.OPEN_READONLY).use { it.version }
            } catch (e: Exception) {
                return@withContext "This is not a Saayu's Collection backup"
            }
            if (version > DB_VERSION) return@withContext "This backup was made by a newer version of the app"

            // Stays behind if the restore stops half way, so clean-up does not act on a mixed state.
            val unfinished = File(context.filesDir, MediaCleaner.RESTORE_MARKER).apply { createNewFile() }
            db.close()
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()
            newDb.copyTo(dbFile, overwrite = true)
            photosDir.deleteRecursively()
            val newPhotos = File(tmp, BackupZip.PHOTOS_DIR)
            if (newPhotos.exists()) newPhotos.copyRecursively(photosDir, overwrite = true) else photosDir.mkdirs()
            // The restored database replaces the parcels too, also with none (a backup from before the Shipping Inbox).
            parcelsDir.deleteRecursively()
            File(tmp, BackupZip.PARCELS_DIR).takeIf { it.exists() }?.copyRecursively(parcelsDir, overwrite = true)
            thumbsDir.deleteRecursively()
            File(tmp, BackupZip.THUMBS_DIR).takeIf { it.exists() }?.copyRecursively(thumbsDir, overwrite = true)
            // Videos only come back if the backup holds them; otherwise those sarees show a thumbnail only.
            val newVideos = File(tmp, BackupZip.VIDEOS_DIR)
            if (newVideos.exists()) {
                videosDir.deleteRecursively()
                newVideos.copyRecursively(videosDir, overwrite = true)
            }
            unfinished.delete()
            null
        } catch (e: Exception) {
            "Restore failed: ${e.message ?: "unknown error"}"
        } finally {
            tmp.deleteRecursively()
        }
    }

    companion object {
        const val DB_NAME = "saayu.db"
        const val DB_VERSION = 15
    }
}
