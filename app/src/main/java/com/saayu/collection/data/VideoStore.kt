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
    data class Saved(val path: String, val thumbPath: String, val durationMs: Long, val sizeBytes: Long)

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
            resolver.openInputStream(uri)?.use { input -> out.outputStream().use { input.copyTo(it) } } ?: return@withContext null
            var duration = 0L
            var thumb = ""
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(out.path)
                duration = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val frame = r.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    val scaled = scaleDown(frame)
                    val thumbName = "$THUMB_DIR/$id.jpg"
                    file(thumbName).outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 80, it) }
                    thumb = thumbName
                }
            } finally {
                r.release()
            }
            Saved(name, thumb, duration, out.length())
        } catch (e: Exception) {
            out?.delete()
            null
        }
    }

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
