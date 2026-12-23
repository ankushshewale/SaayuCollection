package com.saayu.collection.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The parcel photos, kept exactly as they arrived in files/parcels (paths are relative to the files folder).
 * Originals of a share that has not been sorted yet are kept here too, named after the share.
 */
class ParcelStore(context: Context) {
    private val root: File = context.applicationContext.filesDir
    val dir = File(root, DIR)
    val cacheDir: File = context.applicationContext.cacheDir

    /** [relativePath] is from the files folder; a full path (a photo still being looked at) is taken as it is. */
    fun file(relativePath: String) = File(relativePath).takeIf { it.isAbsolute } ?: File(root, relativePath)

    fun hash(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** Stores the bytes unchanged. Null when they are not a picture. */
    fun save(bytes: ByteArray): String? {
        val type = imageType(bytes) ?: return null
        dir.mkdirs()
        val path = "$DIR/${UUID.randomUUID()}.$type"
        file(path).writeBytes(bytes)
        return path
    }

    fun delete(relativePath: String) {
        if (relativePath.startsWith("$DIR/")) file(relativePath).delete()
    }

    fun keepShareOriginal(shareId: Long, bytes: ByteArray) {
        if (imageType(bytes) == null) return
        dir.mkdirs()
        File(dir, "$SHARE$shareId-${hash(bytes)}").writeBytes(bytes)
    }

    fun shareOriginal(shareId: Long, hash: String): ByteArray? = File(dir, "$SHARE$shareId-$hash").takeIf { it.isFile }?.readBytes()

    /** Removes kept originals of shares that are no longer waiting to be sorted. */
    fun dropShareOriginals(waiting: Set<Long>) {
        dir.listFiles()?.filter { it.name.startsWith(SHARE) }?.forEach { f ->
            if (f.name.removePrefix(SHARE).substringBefore('-').toLongOrNull() !in waiting) f.delete()
        }
    }

    private fun imageType(bytes: ByteArray): String? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        return when (o.outMimeType) {
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/heif", "image/heic" -> "heic"
            else -> null
        }
    }

    /** The photo turned the right way up, its longest side at most [maxSide]. */
    fun bitmap(relativePath: String, maxSide: Int): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file(relativePath))) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = max(info.size.width, info.size.height)
            if (longest > maxSide) {
                val s = maxSide.toFloat() / longest
                decoder.setTargetSize((info.size.width * s).roundToInt().coerceAtLeast(1), (info.size.height * s).roundToInt().coerceAtLeast(1))
            }
        }
    }.getOrNull()

    /** A JPEG for the laptop page. */
    fun jpeg(relativePath: String, maxSide: Int): ByteArray? = bitmap(relativePath, maxSide)?.let { b ->
        ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 85, it); b.recycle() }.toByteArray()
    }

    companion object {
        const val DIR = "parcels"
        private const val SHARE = "share-"
    }
}
