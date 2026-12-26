package com.saayu.collection.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Keeps saree videos in the app's private folder, exactly as picked (no compression), plus a small
 * JPEG thumbnail of the first frame for each. Paths are relative to the app files folder.
 */
class VideoStore(context: Context) {
    private val appContext = context.applicationContext
    private val root: File = appContext.filesDir
    private val videoDir = File(root, DIR).apply { mkdirs() }
    private val thumbDir = File(root, THUMB_DIR).apply { mkdirs() }

    /** A saved video: relative paths, length and size. */
    data class Saved(
        val path: String, val thumbPath: String, val durationMs: Long, val sizeBytes: Long,
        /** SHA-256 of the file, worked out while a picked or shared video is copied; empty otherwise. */
        val hash: String = "",
    )

    fun file(relativePath: String) = File(root, relativePath)

    /** Copies one picked video. Returns null if it could not be read. */
    suspend fun import(uri: Uri): Saved? = withContext(Dispatchers.IO) {
        var out: File? = null
        try {
            val resolver = appContext.contentResolver
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(resolver.getType(uri)) ?: "mp4"
            val id = UUID.randomUUID().toString()
            val name = "$DIR/$id.$ext"
            out = file(name)
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            resolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { java.security.DigestInputStream(input, digest).copyTo(it) }
            } ?: return@withContext null
            describe(out, id, name)?.copy(hash = digest.digest().joinToString("") { "%02x".format(it) })
        } catch (e: Exception) {
            out?.delete()
            null
        }
    }

    /** A separate copy of a stored video and its thumbnail. */
    suspend fun duplicate(path: String, thumbPath: String): Pair<String, String>? = withContext(Dispatchers.IO) {
        try {
            val id = UUID.randomUUID().toString()
            val name = "$DIR/$id.${path.substringAfterLast('.')}"
            file(path).copyTo(file(name))
            var thumb = ""
            if (thumbPath.isNotEmpty() && file(thumbPath).isFile) {
                thumb = "$THUMB_DIR/$id.jpg"
                file(thumbPath).copyTo(file(thumb))
            }
            name to thumb
        } catch (e: Exception) {
            null
        }
    }

    /** Takes a video file that arrived in pieces (the laptop view). The source file is moved or copied, then removed. */
    suspend fun importFile(source: File, extension: String): Saved? = withContext(Dispatchers.IO) {
        val ext = extension.lowercase().takeIf { it in EXTENSIONS } ?: return@withContext null
        var out: File? = null
        try {
            val id = UUID.randomUUID().toString()
            val name = "$DIR/$id.$ext"
            out = file(name)
            if (!source.renameTo(out)) { source.copyTo(out, overwrite = true); source.delete() }
            describe(out, id, name) ?: run { out.delete(); null }
        } catch (e: Exception) {
            out?.delete()
            null
        }
    }

    /** Reads length and the first frame. Null when the file is not a video the phone can read. */
    private fun describe(out: File, id: String, name: String): Saved? {
        var duration = 0L
        var thumb = ""
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(out.path)
            if (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == null) return null
            duration = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val frame = r.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            if (frame != null) {
                val scaled = scaleDown(frame)
                val thumbName = "$THUMB_DIR/$id.jpg"
                file(thumbName).outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 80, it) }
                thumb = thumbName
            }
        } catch (e: Exception) {
            return null
        } finally {
            r.release()
        }
        return Saved(name, thumb, duration, out.length())
    }

    /** True for a path this store made (never anything else, so a page cannot ask for another file). */
    fun isStored(path: String) = STORED.matches(path) && file(path).isFile
    fun isStoredThumb(path: String) = STORED_THUMB.matches(path) && file(path).isFile

    private fun scaleDown(b: Bitmap): Bitmap {
        val longest = maxOf(b.width, b.height)
        if (longest <= THUMB_SIDE) return b
        val f = THUMB_SIDE.toFloat() / longest
        return Bitmap.createScaledBitmap(b, (b.width * f).toInt().coerceAtLeast(1), (b.height * f).toInt().coerceAtLeast(1), true)
    }

    fun delete(path: String, thumbPath: String) {
        file(path).delete()
        if (thumbPath.isNotEmpty()) file(thumbPath).delete()
    }

    companion object {
        const val DIR = "videos"
        val EXTENSIONS = setOf("mp4", "mov", "m4v", "webm", "3gp", "mkv")
        private val STORED = Regex("videos/[0-9a-fA-F-]{36}\\.[a-z0-9]{2,4}")
        private val STORED_THUMB = Regex("video_thumbs/[0-9a-fA-F-]{36}\\.jpg")
        const val THUMB_DIR = "video_thumbs"
        private const val THUMB_SIDE = 640

        /** "0:24" or "1:05:30". */
        fun formatDuration(ms: Long): String {
            val total = (ms / 1000).coerceAtLeast(0)
            val h = total / 3600
            val m = (total % 3600) / 60
            val s = total % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
        }

        fun formatSize(bytes: Long): String = when {
            bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
            else -> "${bytes / 1024} KB"
        }
    }
}
