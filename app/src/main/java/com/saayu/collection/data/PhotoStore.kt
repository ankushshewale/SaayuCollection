package com.saayu.collection.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.palette.graphics.Palette
import com.saayu.collection.domain.NamedColor
import com.saayu.collection.domain.SareeColors
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Keeps saree photos in the app's private folder. Picked photos are scaled so the longest
 * side is at most [MAX_SIDE] px and saved as JPEG (quality [JPEG_QUALITY]). Paths stored in
 * the database are relative to the app files folder, so backup and restore can move them.
 */
class PhotoStore(context: Context) {
    private val appContext = context.applicationContext
    private val root: File = appContext.filesDir
    private val dir = File(root, DIR).apply { mkdirs() }

    private val cache = object : LruCache<String, ImageBitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun file(relativePath: String) = File(root, relativePath)

    /** Copies and compresses one picked image. Returns the relative path, or null if it could not be read. */
    suspend fun import(uri: Uri): String? = withContext(Dispatchers.IO) {
        var bitmap: Bitmap? = null
        try {
            val source = ImageDecoder.createSource(appContext.contentResolver, uri)
            // ImageDecoder applies the EXIF rotation for us.
            bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = max(info.size.width, info.size.height)
                if (longest > MAX_SIDE) {
                    val scale = MAX_SIDE.toFloat() / longest
                    decoder.setTargetSize(
                        (info.size.width * scale).roundToInt().coerceAtLeast(1),
                        (info.size.height * scale).roundToInt().coerceAtLeast(1),
                    )
                }
            }
            val name = "$DIR/${UUID.randomUUID()}.jpg"
            val out = file(name)
            out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            name
        } catch (e: Exception) {
            null
        } finally {
            bitmap?.recycle()
        }
    }

    fun delete(relativePath: String) {
        file(relativePath).delete()
        // Drop cached copies of every size for this file.
        cache.snapshot().keys.filter { it.startsWith("$relativePath@") }.forEach { cache.remove(it) }
    }

    /** Loads a photo for display, downsampled so its longest side is about [maxSide] px. */
    suspend fun load(relativePath: String, maxSide: Int): ImageBitmap? {
        val key = "$relativePath@$maxSide"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            val f = file(relativePath)
            if (!f.exists()) return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, bounds)
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(f.path, opts)?.asImageBitmap()?.also { cache.put(key, it) }
        }
    }

    /** Dominant colors of a saved photo, as saree color names, most common first. */
    suspend fun suggestColors(relativePath: String, max: Int = 4): List<NamedColor> = withContext(Dispatchers.IO) {
        val f = file(relativePath)
        if (!f.exists()) return@withContext emptyList()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 200) sample *= 2
        val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return@withContext emptyList()
        try {
            Palette.from(bmp).maximumColorCount(16).generate().swatches
                .sortedByDescending { it.population }
                .map { SareeColors.nearest(it.rgb) }
                .distinctBy { it.name }
                .take(max)
        } finally {
            bmp.recycle()
        }
    }

    companion object {
        const val DIR = "photos"
        const val MAX_SIDE = 1280
        const val JPEG_QUALITY = 80
        private const val CACHE_BYTES = 24 * 1024 * 1024
    }
}
