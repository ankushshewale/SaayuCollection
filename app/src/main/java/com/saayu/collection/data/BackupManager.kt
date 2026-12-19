package com.saayu.collection.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Manual backup to one file (Drive or phone storage, chosen by the file picker) and restore from it. */
class BackupManager(private val context: Context, private val db: AppDatabase) {
    private val dbFile: File get() = context.getDatabasePath(DB_NAME)
    private val photosDir: File get() = File(context.filesDir, PhotoStore.DIR)

    /** Writes the backup to [target]. Returns an error message, or null on success. */
    suspend fun backup(target: Uri): String? = withContext(Dispatchers.IO) {
        try {
            // Fold the write-ahead log into the main database file first.
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
            val out = context.contentResolver.openOutputStream(target, "wt") ?: return@withContext "Could not write the file"
            BackupZip.write(out, dbFile, photosDir)
            null
        } catch (e: Exception) {
            "Backup failed: ${e.message ?: "unknown error"}"
        }
    }

    /**
     * Replaces everything in the app with the contents of the backup at [source].
     * Returns an error message, or null on success; the app must then be restarted.
     */
    suspend fun restore(source: Uri): String? = withContext(Dispatchers.IO) {
        val tmp = File(context.cacheDir, "restore")
        try {
            tmp.deleteRecursively()
            tmp.mkdirs()
            val input = context.contentResolver.openInputStream(source) ?: return@withContext "Could not read the file"
            input.use { BackupZip.extract(it, tmp) }
            val newDb = File(tmp, BackupZip.DB_ENTRY)
            if (!newDb.exists()) return@withContext "This is not a Saayu's Collection backup"
            val version = try {
                SQLiteDatabase.openDatabase(newDb.path, null, SQLiteDatabase.OPEN_READONLY).use { it.version }
            } catch (e: Exception) {
                return@withContext "This is not a Saayu's Collection backup"
            }
            if (version > DB_VERSION) return@withContext "This backup was made by a newer version of the app"

            db.close()
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()
            newDb.copyTo(dbFile, overwrite = true)
            photosDir.deleteRecursively()
            val newPhotos = File(tmp, BackupZip.PHOTOS_DIR)
            if (newPhotos.exists()) newPhotos.copyRecursively(photosDir, overwrite = true) else photosDir.mkdirs()
            null
        } catch (e: Exception) {
            "Restore failed: ${e.message ?: "unknown error"}"
        } finally {
            tmp.deleteRecursively()
        }
    }

    companion object {
        const val DB_NAME = "saayu.db"
        const val DB_VERSION = 4
    }
}
