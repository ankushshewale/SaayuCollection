package com.saayu.collection.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import com.saayu.collection.domain.LogoBackground
import com.saayu.collection.domain.LogoChoice
import com.saayu.collection.domain.LogoForm
import com.saayu.collection.domain.LogoLayout
import com.saayu.collection.domain.LogoPlace
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Draws the logo on copies of pictures, for the phone's shares and the laptop's downloads alike.
 * It only ever reads originals. The artwork is the approved one, trimmed of its empty margins; the same
 * files are served to the laptop page. Call from a background thread.
 */
class LogoStamp(private val context: Context) {
    private val artwork = HashMap<String, Bitmap>()

    private fun art(form: LogoForm, background: LogoBackground): Bitmap {
        val name = when {
            background == LogoBackground.BURGUNDY -> "logo_gold"
            form == LogoForm.PEACOCK -> "logo_peacock"
            else -> "logo_full"
        }
        return synchronized(artwork) {
            artwork.getOrPut(name) { context.assets.open("web/$name.png").use { BitmapFactory.decodeStream(it) } }
        }
    }

    /** Height for a width of 1, for placing the logo. */
    fun heightPerWidth(form: LogoForm, background: LogoBackground): Float {
        val a = art(form, background)
        return LogoLayout.heightPerWidth(a.width, a.height, background != LogoBackground.CLEAR)
    }

    /** Draws the logo of [choice] over [picture], the area of [canvas] that holds the photo. */
    fun draw(canvas: Canvas, picture: RectF, choice: LogoChoice, key: String, form: LogoForm = choice.shownForm, keepClear: Float = 0f) {
        if (!choice.has(key)) return
        val shown = if (choice.background == LogoBackground.BURGUNDY) LogoForm.PEACOCK else form
        val r = LogoLayout.rect(picture.width(), picture.height(), heightPerWidth(shown, choice.background), choice.placeFor(key), keepClear)
        draw(canvas, RectF(picture.left + r.left, picture.top + r.top, picture.left + r.left + r.width, picture.top + r.top + r.height), shown, choice.background)
    }

    /** Draws the logo to fill [box], for places that work the box out themselves, such as the invoice's band. */
    fun drawAt(canvas: Canvas, box: RectF, choice: LogoChoice) = draw(canvas, box, choice.shownForm, choice.background)

    private fun draw(canvas: Canvas, box: RectF, form: LogoForm, background: LogoBackground) {
        val a = art(form, background)
        val smooth = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        if (background == LogoBackground.CLEAR) {
            canvas.drawBitmap(a, null, box, smooth)
            return
        }
        val corner = box.width() * LogoLayout.CORNER
        val plate = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (background == LogoBackground.WHITE) Color.WHITE else BURGUNDY
            setShadowLayer(box.width() * 0.02f, 0f, box.width() * 0.006f, 0x55000000)
        }
        canvas.drawRoundRect(box, corner, corner, plate)
        val pad = box.width() * LogoLayout.PAD
        canvas.drawBitmap(a, null, RectF(box.left + pad, box.top + pad, box.right - pad, box.bottom - pad), smooth)
    }

    /** The logo by itself, [width] pixels wide, for the editor's preview: the same drawing as on the copies. */
    fun preview(form: LogoForm, background: LogoBackground, width: Int): Bitmap {
        val shown = if (background == LogoBackground.BURGUNDY) LogoForm.PEACOCK else form
        val out = Bitmap.createBitmap(width, maxOf(1, (width * heightPerWidth(shown, background)).toInt()), Bitmap.Config.ARGB_8888)
        draw(Canvas(out), RectF(0f, 0f, out.width.toFloat(), out.height.toFloat()), shown, background)
        return out
    }

    /** A new bitmap of [source] with the logo, the right way up and at full size; null if it cannot be read. */
    private fun stamped(source: File, choice: LogoChoice, key: String, most: Int? = null): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(source)) { decoder, info, _ ->
            if (most != null) {
                var sample = 1
                while (maxOf(info.size.width, info.size.height) / sample > most) sample *= 2
                decoder.setTargetSampleSize(sample)
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = true
        }.also { draw(Canvas(it), RectF(0f, 0f, it.width.toFloat(), it.height.toFloat()), choice, key) }
    }.getOrNull()

    /** [bitmap] with the logo in a white strip under it, placed left, centre or right. Nothing on it is covered. */
    private fun withStrip(bitmap: Bitmap, choice: LogoChoice, key: String): Bitmap {
        val w = bitmap.width.toFloat()
        val margin = LogoLayout.MARGIN * w
        val place = choice.placeFor(key)
        val logoW = place.size * w
        val logoH = logoW * heightPerWidth(choice.shownForm, choice.background)
        val out = Bitmap.createBitmap(bitmap.width, bitmap.height + (logoH + 2 * margin).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        val left = margin + place.x * (w - 2 * margin - logoW)
        draw(canvas, RectF(left, bitmap.height + margin, left + logoW, bitmap.height + margin + logoH), choice.shownForm, choice.background)
        bitmap.recycle()
        return out
    }

    /**
     * A parcel photo as it will go out: the preview and the copy are this same picture. On the photo the logo
     * always sits at the bottom, away from the address. [most] makes a smaller one for looking at: labels
     * are kept at full camera size. Null when it cannot be read or there is no memory for it.
     */
    fun parcel(source: File, choice: LogoChoice, key: String, most: Int? = null): Bitmap? = runCatching {
        if (!choice.has(key)) return@runCatching stamped(source, choice, key, most)
        if (!choice.below) {
            val low = choice.copy(place = choice.place.copy(y = 1f), own = choice.own.mapValues { it.value.copy(y = 1f) })
            return@runCatching stamped(source, low, key, most)
        }
        stamped(source, choice.copy(on = false), key, most)?.let { withStrip(it, choice, key) }
    }.getOrNull()

    /**
     * The file to share for [source]: itself when this picture has no logo, otherwise a JPEG copy named
     * [name] in [folder] (a folder of the cache). A picture that cannot be drawn on is an error, not a
     * silent share without the logo.
     */
    fun copy(source: File, choice: LogoChoice, key: String, folder: File, name: String, parcel: Boolean = false): File {
        if (!choice.has(key)) return source
        val bitmap = (if (parcel) parcel(source, choice, key) else stamped(source, choice, key)) ?: throw java.io.IOException("The logo could not be added to a picture")
        folder.mkdirs()
        val out = File(folder, "$name.jpg")
        FileOutputStream(out).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bitmap.recycle()
        return out
    }

    /** The bytes to download for [source], or null when this picture has no logo. */
    fun bytes(source: File, choice: LogoChoice, key: String, parcel: Boolean = false): ByteArray? {
        if (!choice.has(key)) return null
        val bitmap = (if (parcel) parcel(source, choice, key) else stamped(source, choice, key)) ?: throw java.io.IOException("The logo could not be added to a picture")
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it); bitmap.recycle() }.toByteArray()
    }

    private companion object {
        val BURGUNDY = Color.parseColor("#79051C")
    }
}
