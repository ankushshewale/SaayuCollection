package com.saayu.collection.data

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** The backup file: one zip holding the database and the saree photos. */
object BackupZip {
    const val DB_ENTRY = "saayu.db"
    const val PHOTOS_DIR = "photos"
    const val VIDEOS_DIR = "videos"
    const val THUMBS_DIR = "video_thumbs"
    const val PARCELS_DIR = "parcels"

    fun write(out: OutputStream, dbFile: File, photosDir: File, thumbsDir: File? = null, videosDir: File? = null, parcelsDir: File? = null) {
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(DB_ENTRY))
            dbFile.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
            photosDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name }?.forEach { f ->
                zip.putNextEntry(ZipEntry("$PHOTOS_DIR/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            // Thumbnails are small and always saved; the videos themselves only when asked for.
            thumbsDir?.listFiles()?.filter { it.isFile }?.sortedBy { it.name }?.forEach { f ->
                zip.putNextEntry(ZipEntry("$THUMBS_DIR/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            parcelsDir?.listFiles()?.filter { it.isFile }?.sortedBy { it.name }?.forEach { f ->
                zip.putNextEntry(ZipEntry("$PARCELS_DIR/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            videosDir?.listFiles()?.filter { it.isFile }?.sortedBy { it.name }?.forEach { f ->
                zip.putNextEntry(ZipEntry("$VIDEOS_DIR/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Unpacks into [target]. Throws if an entry would land outside it. */
    fun extract(input: InputStream, target: File) {
        val root = target.canonicalFile
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val dest = File(root, entry.name).canonicalFile
                require(dest.path.startsWith(root.path + File.separator)) { "Unsafe file in backup" }
                if (entry.isDirectory) {
                    dest.mkdirs()
                } else {
                    dest.parentFile?.mkdirs()
                    dest.outputStream().use { zip.copyTo(it) }
                }
            }
        }
    }
}
