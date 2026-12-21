package com.saayu.collection.ui.sarees

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import java.io.File
import java.io.FileOutputStream

/** One photo to turn into a label card. `color` is empty for a photo that has no color. */
data class CardSpec(val photo: File, val name: String, val code: String, val color: String, val colorHex: String)

enum class CardStyle {
    /** Cream strip with the saree name first. Sent to customers. */
    CUSTOMER,

    /** White strip with the color first, large. Sent to the wholesaler to check a color. */
    WHOLESALER,
}

private val PLUM = Color.parseColor("#7A1F4B")
private val CREAM = Color.parseColor("#FBF7F2")
private val GRAY = Color.parseColor("#5E5E5E")
private val INK = Color.parseColor("#2B2B2B")

/**
 * Draws each photo with a label strip under it (name, code, color) and saves it as a JPEG in the cache
 * folder. The original photos are never touched. Call from a background thread.
 */
fun buildLabelCards(context: Context, specs: List<CardSpec>, style: CardStyle): List<File> {
    val dir = File(context.cacheDir, "label_cards").also { it.mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val stamp = System.currentTimeMillis()
    return specs.mapIndexedNotNull { index, spec ->
        val photo = BitmapFactory.decodeFile(spec.photo.path) ?: return@mapIndexedNotNull null
        val card = drawCard(photo, spec, style)
        photo.recycle()
        val out = File(dir, "card_${stamp}_${index + 1}.jpg")
        FileOutputStream(out).use { card.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        card.recycle()
        out
    }
}

private fun drawCard(photo: Bitmap, spec: CardSpec, style: CardStyle): Bitmap {
    val w = photo.width
    val u = w / 1080f
    val pad = 48f * u
    val maxText = w - 2 * pad
    val lines = labelLines(spec, style)

    fun paint(sizeUnits: Float, bold: Boolean, color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = sizeUnits * u
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    // The first line is the headline; shrink it until it fits on one line.
    val headSize = lines.first().size
    val head = paint(headSize, true, lines.first().color)
    val dotSpace = if (lines.first().dot) 1.0f * head.textSize else 0f
    while (head.measureText(lines.first().text) + dotSpace > maxText && head.textSize > 30f * u) head.textSize -= 1f
    val rest = lines.drop(1).map { it to paint(it.size, false, it.color) }

    val gap = 12f * u
    var height = pad * 0.8f + head.textSize
    rest.forEach { (_, p) -> height += gap + p.textSize }
    height += pad * 0.8f

    val bitmap = Bitmap.createBitmap(w, photo.height + height.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(if (style == CardStyle.CUSTOMER) CREAM else Color.WHITE)
    canvas.drawBitmap(photo, 0f, 0f, null)

    var y = photo.height + pad * 0.8f + head.textSize * 0.85f
    var x = pad
    if (lines.first().dot) {
        val r = head.textSize * 0.32f
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = parseHex(spec.colorHex) }
        canvas.drawCircle(x + r, y - head.textSize * 0.3f, r, dot)
        x += r * 2 + 0.3f * head.textSize
    }
    canvas.drawText(lines.first().text, x, y, head)
    for ((line, p) in rest) {
        y += gap + p.textSize
        var lx = pad
        if (line.dot) {
            val r = p.textSize * 0.28f
            val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = parseHex(spec.colorHex) }
            canvas.drawCircle(lx + r, y - p.textSize * 0.3f, r, dot)
            lx += r * 2 + 0.3f * p.textSize
        }
        canvas.drawText(line.text, lx, y, p)
    }
    return bitmap
}

private class Line(val text: String, val size: Float, val color: Int, val dot: Boolean = false)

private fun labelLines(spec: CardSpec, style: CardStyle): List<Line> {
    val code = spec.code.takeIf { it.isNotBlank() }?.let { "Code: $it" }
    return when (style) {
        CardStyle.CUSTOMER -> listOfNotNull(
            Line(spec.name, 52f, PLUM),
            code?.let { Line(it, 40f, GRAY) },
            spec.color.takeIf { it.isNotBlank() }?.let { Line("Color: $it", 40f, GRAY, dot = true) },
        )
        CardStyle.WHOLESALER -> if (spec.color.isNotBlank()) {
            listOfNotNull(
                Line(spec.color, 66f, INK, dot = true),
                Line(spec.name, 42f, GRAY),
                code?.let { Line(it, 42f, GRAY) },
            )
        } else {
            listOfNotNull(Line(spec.name, 56f, INK), code?.let { Line(it, 42f, GRAY) })
        }
    }
}

private fun parseHex(hex: String): Int = try {
    Color.parseColor(if (hex.startsWith("#")) hex else "#$hex")
} catch (_: Exception) {
    Color.GRAY
}
