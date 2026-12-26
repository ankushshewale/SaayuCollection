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
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

    private fun key(relativePath: String, maxSide: Int, fill: IntSize?) =
        if (fill == null) "$relativePath@$maxSide" else "$relativePath@${fill.width}x${fill.height}"

    /** The picture [load] would give, if it is already in memory. */
    fun cached(relativePath: String, maxSide: Int, fill: IntSize? = null): ImageBitmap? = cache.get(key(relativePath, maxSide, fill))

    /** Only a few pictures are decoded at once; one that scrolls away while waiting is never decoded. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val decoding = Dispatchers.IO.limitedParallelism(4)

    /**
     * Loads a photo for display, downsampled so its longest side is about [maxSide] px. With [fill] (the pixels of a
     * cropped box) it is instead scaled to just cover that box, never enlarged.
     */
    suspend fun load(relativePath: String, maxSide: Int, fill: IntSize? = null): ImageBitmap? {
        val key = key(relativePath, maxSide, fill)
        cache.get(key)?.let { return it }
        return withContext(decoding) {
            val f = file(relativePath)
            if (!f.exists()) return@withContext null
            val bitmap = if (fill != null) decodeToFill(f, fill) else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, bounds)
                var sample = 1
                while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
                BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
            }
            bitmap?.asImageBitmap()?.also { cache.put(key, it) }
        }
    }

    private fun decodeToFill(f: File, box: IntSize): Bitmap? = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = max(box.width.toFloat() / info.size.width, box.height.toFloat() / info.size.height)
            if (scale < 1f) {
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1),
                )
            }
        }
    } catch (e: Exception) {
        null
    }

    data class ColorShare(val color: NamedColor, val share: Float)

    /** Dominant colors of a saved photo, as saree color names, most common first. */
    suspend fun suggestColors(relativePath: String, max: Int = 1): List<NamedColor> =
        colorShares(relativePath, max).map { it.color }

    /**
     * The saree's color in a photo: one color only (the body, see [SareeColors.bodyColor]), with share 1.
     * The list shape is kept so the phone and laptop screens need no change.
     */
    suspend fun colorShares(relativePath: String, max: Int = 1): List<ColorShare> = withContext(Dispatchers.IO) {
        val f = file(relativePath)
        if (!f.exists()) return@withContext emptyList()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 240) sample *= 2
        val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return@withContext emptyList()
        try {
            val pixels = IntArray(bmp.width * bmp.height)
            bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            listOf(ColorShare(SareeColors.bodyColor(pixels, bmp.width, bmp.height), 1f))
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
