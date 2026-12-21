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
    private val thumbDir = File(appContext.cacheDir, "thumbs").apply { mkdirs() }

    private val cache = object : LruCache<String, ImageBitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun file(relativePath: String) = File(root, relativePath)

    /** Copies and compresses one picked image. Returns the relative path, or null if it could not be read. */
    suspend fun import(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            decodeAndSave(ImageDecoder.createSource(appContext.contentResolver, uri))
        } catch (e: Exception) {
            null
        }
    }

    /** Same as [import] for an image that arrived as bytes (the laptop view upload). */
    suspend fun importBytes(bytes: ByteArray): String? = withContext(Dispatchers.IO) {
        try {
            decodeAndSave(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes)))
        } catch (e: Exception) {
            null
        }
    }

    private fun decodeAndSave(source: ImageDecoder.Source): String? {
        var bitmap: Bitmap? = null
        try {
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
            return name
        } catch (e: Exception) {
            return null
        } finally {
            bitmap?.recycle()
        }
    }

    /** True for a path this store made ("photos/<uuid>.jpg") whose file is there. Anything else is refused. */
    fun isStored(relativePath: String): Boolean = STORED_PATH.matches(relativePath) && file(relativePath).isFile

    /** A small JPEG of a stored photo (longest side about [maxSide] px), kept in the cache folder. For the laptop view. */
    suspend fun thumbnail(relativePath: String, maxSide: Int): ByteArray? = withContext(Dispatchers.IO) {
        if (!isStored(relativePath)) return@withContext null
        val cached = File(thumbDir, relativePath.substringAfter('/').removeSuffix(".jpg") + "_$maxSide.jpg")
        if (cached.isFile) return@withContext cached.readBytes()
        val f = file(relativePath)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@withContext null
        try {
            val out = java.io.ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 78, out)
            out.toByteArray().also { runCatching { cached.writeBytes(it) } }
        } finally {
            bmp.recycle()
        }
    }

    /** Makes a separate copy of a stored photo, so deleting one saree's photo never removes the other's. Returns the new relative path. */
    suspend fun duplicate(relativePath: String): String? = withContext(Dispatchers.IO) {
        try {
            val name = "$DIR/${UUID.randomUUID()}.jpg"
            file(relativePath).copyTo(file(name))
            name
        } catch (e: Exception) {
            null
        }
    }

    fun delete(relativePath: String) {
        file(relativePath).delete()
        thumbDir.listFiles { f -> f.name.startsWith(relativePath.substringAfter('/').removeSuffix(".jpg") + "_") }?.forEach { it.delete() }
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

    data class ColorShare(val color: NamedColor, val share: Float)

    /** Dominant colors of a saved photo, as saree color names, most common first. */
    suspend fun suggestColors(relativePath: String, max: Int = 4): List<NamedColor> =
        colorShares(relativePath, max).map { it.color }

    /**
     * The saree's colors in a photo with how much of the saree each covers. The saree is usually in the
     * middle of the photo, so the centre counts most and the edges (garden, wall) count little.
     * Very grey pixels count less than strongly coloured ones, but cream and white sarees still show up.
     */
    suspend fun colorShares(relativePath: String, max: Int = 4): List<ColorShare> = withContext(Dispatchers.IO) {
        val f = file(relativePath)
        if (!f.exists()) return@withContext emptyList()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 120) sample *= 2
        val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return@withContext emptyList()
        try {
            val w = bmp.width
            val h = bmp.height
            val pixels = IntArray(w * h)
            bmp.getPixels(pixels, 0, w, 0, 0, w, h)
            val weights = HashMap<String, Double>()
            val named = HashMap<String, NamedColor>()
            val cache = HashMap<Int, NamedColor>()
            val hsv = FloatArray(3)
            var total = 0.0
            for (y in 0 until h) {
                val dy = (y + 0.5f) / h - 0.55f
                for (x in 0 until w) {
                    val dx = (x + 0.5f) / w - 0.5f
                    val centre = Math.exp(-((dx * dx) / 0.08 + (dy * dy) / 0.12))
                    val rgb = pixels[y * w + x] and 0xFFFFFF
                    android.graphics.Color.RGBToHSV((rgb shr 16) and 255, (rgb shr 8) and 255, rgb and 255, hsv)
                    val colourful = 0.35 + 0.65 * hsv[1]
                    val weight = centre * colourful
                    val color = cache.getOrPut(rgb shr 3) { SareeColors.nearest(rgb) }
                    weights[color.name] = (weights[color.name] ?: 0.0) + weight
                    named[color.name] = color
                    total += weight
                }
            }
            if (total <= 0.0) return@withContext emptyList()
            weights.entries.sortedByDescending { it.value }
                .map { ColorShare(named.getValue(it.key), (it.value / total).toFloat()) }
                .filter { it.share >= 0.06f }
                .take(max)
        } finally {
            bmp.recycle()
        }
    }

    companion object {
        const val DIR = "photos"
        private val STORED_PATH = Regex("photos/[0-9a-fA-F-]{36}\\.jpg")
        const val MAX_SIDE = 1280
        const val JPEG_QUALITY = 80
        private const val CACHE_BYTES = 24 * 1024 * 1024
    }
}
