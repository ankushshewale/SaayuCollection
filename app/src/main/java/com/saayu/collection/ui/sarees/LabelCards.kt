package com.saayu.collection.ui.sarees

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.saayu.collection.domain.CardFields
import java.io.File
import java.io.FileOutputStream

/** One photo to turn into a label card. `color` is empty for a photo that has no color. */
data class CardSpec(
    val photo: File,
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
fun buildLabelCards(context: Context, specs: List<CardSpec>, style: CardStyle, fields: CardFields = CardFields.SAREE, folder: String = "label_cards"): List<File> = synchronized(labelCardLock) {
    val dir = File(context.cacheDir, folder).also { it.mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val stamp = System.currentTimeMillis()
    specs.mapIndexedNotNull { index, spec ->
        val photo = BitmapFactory.decodeFile(spec.photo.path) ?: return@mapIndexedNotNull null
        val card = drawCard(photo, spec, style, fields)
        photo.recycle()
        val out = File(dir, "card_${stamp}_${index + 1}.jpg")
        FileOutputStream(out).use { card.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        card.recycle()
        out
    }
}

private fun drawCard(photo: Bitmap, spec: CardSpec, style: CardStyle, fields: CardFields): Bitmap {
    val w = photo.width
    val u = w / 1080f
    val pad = 48f * u
    val maxText = w - 2 * pad
    val lines = labelLines(spec, style, fields)
    if (lines.isEmpty()) return photo.copy(Bitmap.Config.ARGB_8888, false)

    fun paint(sizeUnits: Float, bold: Boolean, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = sizeUnits * u
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    // Each row to draw: its text, its paint and whether it starts with a color dot.
    class Row(val text: String, val paint: Paint, val dot: Boolean, val topGap: Float)

    val rows = mutableListOf<Row>()
    lines.forEachIndexed { i, line ->
        val p = paint(line.size, i == 0 || line.bold, line.color)
        val dotSpace = if (line.dot) p.textSize * 0.6f else 0f
        if (i == 0) {
            // The headline shrinks until it fits on one line.
            while (p.measureText(line.text) + dotSpace > maxText && p.textSize > 30f * u) p.textSize -= 1f
            rows += Row(line.text, p, line.dot, 0f)
        } else if (line.wrap) {
            wrapText(line.text, p, maxText).forEachIndexed { j, part -> rows += Row(part, p, false, if (j == 0) line.gapBefore * u else 0f) }
        } else {
            rows += Row(line.text, p, line.dot, line.gapBefore * u)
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

    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = parseHex(spec.colorHex) }
    var y = photo.height + pad * 0.8f
    rows.forEachIndexed { i, r ->
        y += (if (i == 0) 0f else gap + r.topGap) + r.paint.textSize * (if (i == 0) 0.85f else 1f)
        var x = pad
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

/** Breaks [text] into lines no wider than [maxWidth], at spaces (new lines in the text are kept). */
private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
    val out = mutableListOf<String>()
    for (paragraph in text.split("\n")) {
        var line = ""
        for (word in paragraph.split(" ").filter { it.isNotEmpty() }) {
            val next = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(next) <= maxWidth || line.isEmpty()) line = next else { out += line; line = word }
        }
        if (line.isNotEmpty()) out += line
    }
    return out
}

private class Line(
    val text: String,
    val size: Float,
    val color: Int,
    val dot: Boolean = false,
    val bold: Boolean = false,
    val wrap: Boolean = false,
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
            deliver.forEach { add(Line(it, 38f, INK, wrap = true)) }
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
