package com.saayu.collection.ui.sarees

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.saayu.collection.data.LogoStamp
import com.saayu.collection.domain.LogoChoice
import com.saayu.collection.ui.brand.CardType
import com.saayu.collection.domain.CardFields
import java.io.File
import java.io.FileOutputStream

/** One photo to turn into a label card. `color` is empty for a photo that has no color. */
data class CardSpec(
    /** Null draws a "Photo not available" box: another color's picture is never put in its place. */
    val photo: File?,
    val name: String,
    val code: String,
    val color: String,
    val colorHex: String,
    val quantity: Int = 1,
    /** Price shown under the photo; 0 for none. */
    val price: Int = 0,
    val customerName: String = "",
    val contact: String = "",
    val address: String = "",
    val taluka: String = "",
    val district: String = "",
    val state: String = "",
    val pincode: String = "",
)

enum class CardStyle {
    /** Cream strip with the saree name first. Sent to customers. */
    CUSTOMER,

    /** White strip with the color first, large. Sent to the wholesaler to check a color. */
    WHOLESALER,
}

/** One set of cards at a time: each build empties the folder. */
internal val labelCardLock = Any()

private val PLUM = Color.parseColor("#79051C")
private val CREAM = Color.parseColor("#FBF7F2")
private val GRAY = Color.parseColor("#5E5E5E")
private val INK = Color.parseColor("#2B2B2B")

/**
 * Draws each photo with a label strip under it (name, code, color) and saves it as a JPEG in the cache
 * folder. The original photos are never touched. Call from a background thread.
 */
fun buildLabelCards(context: Context, specs: List<CardSpec>, style: CardStyle, fields: CardFields = CardFields.SAREE, folder: String = "label_cards", logo: LogoChoice = LogoChoice()): List<File> = synchronized(labelCardLock) {
    val stamper = LogoStamp(context)
    val type = CardType(context)
    val dir = File(context.cacheDir, folder).also { it.mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val stamp = System.currentTimeMillis()
    specs.mapIndexedNotNull { index, spec ->
        val own = spec.photo?.let { BitmapFactory.decodeFile(it.path) }
        val photo = own ?: noPhoto(type)
        val card = drawCard(photo, spec, style, fields, type) { canvas, picture -> if (own != null) stamper.draw(canvas, picture, logo, spec.photo!!.path) }
        photo.recycle()
        val out = File(dir, "card_${stamp}_${index + 1}.jpg")
        FileOutputStream(out).use { card.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        card.recycle()
        out
    }
}

/**
 * Pictures shared as they are: the originals themselves, or, for those that get the logo, stamped copies in
 * the cache folder [folder], which is emptied first. Call from a background thread.
 */
fun withLogo(context: Context, files: List<File>, logo: LogoChoice, folder: String, parcel: Boolean = false): List<File> = synchronized(labelCardLock) {
    if (files.none { logo.has(it.path) }) return@synchronized files
    val dir = File(context.cacheDir, folder).also { it.mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val stamper = LogoStamp(context)
    val stamp = System.currentTimeMillis()
    files.mapIndexed { i, file -> stamper.copy(file, logo, file.path, dir, "photo_${stamp}_${i + 1}", parcel) }
}

private fun noPhoto(type: CardType): Bitmap {
    val box = Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(box)
    canvas.drawColor(CREAM)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GRAY; textSize = 56f; typeface = type.regular; textAlign = Paint.Align.CENTER }
    canvas.drawText("Photo not available", 540f, 560f, p)
    return box
}

private fun drawCard(photo: Bitmap, spec: CardSpec, style: CardStyle, fields: CardFields, type: CardType, stamp: (Canvas, RectF) -> Unit): Bitmap {
    val w = photo.width
    val u = w / 1080f
    val pad = 48f * u
    val maxText = w - 2 * pad
    val lines = labelLines(spec, style, fields)
    val whole = RectF(0f, 0f, photo.width.toFloat(), photo.height.toFloat())
    if (lines.isEmpty()) return photo.copy(Bitmap.Config.ARGB_8888, true).also { stamp(Canvas(it), whole) }

    fun paint(sizeUnits: Float, bold: Boolean, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = sizeUnits * u
        typeface = if (bold) type.bold else type.regular
    }

    // Each row to draw: its text, its paint and whether it starts with a color dot.
    class Row(val text: String, val paint: Paint, val dot: Boolean, val topGap: Float, val indent: Float = 0f)

    val rows = mutableListOf<Row>()
    lines.forEachIndexed { i, line ->
        val p = paint(line.size, i == 0 || line.bold, line.color)
        val dotSpace = if (line.dot) p.textSize * 0.9f else 0f
        // The headline shrinks a little to stay on one line; anything still too long wraps, never leaving the card.
        if (i == 0) while (p.measureText(line.text) + dotSpace > maxText && p.textSize > 44f * u) p.textSize -= 1f
        val indent = if (line.dot) p.textSize * 0.9f else 0f
        wrapToWidth(line.text, p, maxText - indent).forEachIndexed { j, part ->
            rows += Row(part, p, line.dot && j == 0, if (j == 0 && i > 0) line.gapBefore * u else 0f, if (j == 0) 0f else indent)
        }
    }

    val gap = 12f * u
    var height = pad * 0.8f
    rows.forEachIndexed { i, r -> height += (if (i == 0) 0f else gap + r.topGap) + r.paint.textSize }
    height += pad * 0.8f

    val bitmap = Bitmap.createBitmap(w, photo.height + height.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(if (style == CardStyle.CUSTOMER) CREAM else Color.WHITE)
    canvas.drawBitmap(photo, 0f, 0f, null)
    // The logo lies on the photo only, never on the label strip under it.
    stamp(canvas, whole)

    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = parseHex(spec.colorHex) }
    var y = photo.height + pad * 0.8f
    rows.forEachIndexed { i, r ->
        y += (if (i == 0) 0f else gap + r.topGap) + r.paint.textSize * (if (i == 0) 0.85f else 1f)
        var x = pad + r.indent
        if (r.dot) {
            val radius = r.paint.textSize * 0.3f
            canvas.drawCircle(x + radius, y - r.paint.textSize * 0.3f, radius, dotPaint)
            x += radius * 2 + 0.3f * r.paint.textSize
        }
        canvas.drawText(r.text, x, y, r.paint)
        if (i == 0) y += r.paint.textSize * 0.15f
    }
    return bitmap
}

private class Line(
    val text: String,
    val size: Float,
    val color: Int,
    val dot: Boolean = false,
    val bold: Boolean = false,
    val gapBefore: Float = 0f,
)

private fun labelLines(spec: CardSpec, style: CardStyle, f: CardFields): List<Line> {
    val name = spec.name.takeIf { f.name && it.isNotBlank() }
    val code = spec.code.takeIf { f.code && it.isNotBlank() }?.let { "Code: $it" }
    val color = spec.color.takeIf { f.color && it.isNotBlank() }
    val base: List<Line> = when (style) {
        CardStyle.CUSTOMER -> listOfNotNull(
            name?.let { Line(it, 52f, PLUM) },
            code?.let { Line(it, 40f, GRAY) },
            color?.let { Line("Color: $it", 40f, GRAY, dot = true) },
        )
        CardStyle.WHOLESALER -> listOfNotNull(
            color?.let { Line(it, 66f, INK, dot = true) },
            name?.let { Line(it, 42f, GRAY) },
            code?.let { Line(it, 42f, GRAY) },
        )
    }.mapIndexed { i, line ->
        // The first line shown is the headline, whichever detail it is.
        if (i == 0 && style == CardStyle.CUSTOMER) Line(line.text, 52f, PLUM, line.dot)
        else if (i == 0 && style == CardStyle.WHOLESALER && !line.dot) Line(line.text, 56f, INK, line.dot)
        else line
    }
    val deliver = deliveryText(f, spec.customerName, spec.contact, spec.address, spec.taluka, spec.district, spec.state, spec.pincode)
    val priceLine = if (f.price && spec.price > 0) Line("Price: ₹${java.text.NumberFormat.getIntegerInstance(java.util.Locale("en", "IN")).format(spec.price)}", 40f, GRAY) else null
    val qty = if (f.quantity) Line("Quantity: ${spec.quantity}", 40f, GRAY) else null
    val tail = buildList {
        qty?.let { add(it) }
        priceLine?.let { add(it) }
        if (deliver.isNotEmpty()) {
            add(Line("Deliver to", 38f, PLUM, bold = true, gapBefore = if (base.isEmpty()) 0f else 22f))
            deliver.forEach { add(Line(it, 38f, INK)) }
        }
    }
    return base + tail
}

/** The delivery block of a card: each detail with its own label, shown only when ticked. */
fun deliveryText(f: CardFields, name: String, mobile: String, address: String, taluka: String, district: String, state: String, pincode: String): List<String> {
    fun labelled(on: Boolean, label: String, value: String) = value.takeIf { on && it.isNotBlank() }?.let { "$label: $it" }
    return listOfNotNull(
        labelled(f.customerName, "Name", name),
        labelled(f.contact, "Mobile", mobile),
        labelled(f.address, "Address", address),
        labelled(f.taluka, "Taluka", taluka),
        labelled(f.district, "District", district),
        labelled(f.state, "State", state),
        labelled(f.pincode, "Pin code", pincode),
    )
}

private fun parseHex(hex: String): Int = try {
    Color.parseColor(if (hex.startsWith("#")) hex else "#$hex")
} catch (_: Exception) {
    Color.GRAY
}
