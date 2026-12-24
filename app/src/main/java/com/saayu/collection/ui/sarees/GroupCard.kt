package com.saayu.collection.ui.sarees

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.saayu.collection.domain.CardFields
import java.io.File
import java.io.FileOutputStream

/** The most saree lines on one group card; more go on further cards. */
const val GROUP_CARD_LINES = 4

/** One line of an order on a group card. [photo] is null when there is none; the line is still listed. */
data class GroupLine(val photo: File?, val name: String, val code: String, val color: String, val colorHex: String, val quantity: Int, val price: Int = 0)

private val PLUM = Color.parseColor("#79051C")
private val CREAM = Color.parseColor("#FBF7F2")
private val GRAY = Color.parseColor("#5E5E5E")
private val INK = Color.parseColor("#2B2B2B")
private val EDGE = Color.parseColor("#E5D8DF")

private const val WIDTH = 1080
private const val MARGIN = 28f
private const val GAP = 24f
private const val TILE = (WIDTH - 2 * MARGIN - GAP) / 2
private const val PHOTO = 560f
private const val PAD = 18f

private fun text(size: Float, color: Int, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    textSize = size
    this.color = color
    typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
}

/** Lines no wider than [width]; a word too long for a line on its own is broken. */
internal fun wrapToWidth(value: String, paint: Paint, width: Float): List<String> {
    val out = mutableListOf<String>()
    value.split("\n").forEach { paragraph ->
        var line = ""
        paragraph.split(" ").filter { it.isNotEmpty() }.forEach { word ->
            val next = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(next) <= width) {
                line = next
            } else {
                if (line.isNotEmpty()) out += line
                var rest = word
                while (rest.length > 1 && paint.measureText(rest) > width) {
                    val cut = paint.breakText(rest, true, width, null).coerceAtLeast(1)
                    out += rest.take(cut)
                    rest = rest.drop(cut)
                }
                line = rest
            }
        }
        if (line.isNotEmpty()) out += line
    }
    return out
}

/** [dot] is the colour of a dot before the text; [gap] is the room above the row. */
private class Row(val text: String, val paint: Paint, val dot: Int? = null, val gap: Float = 12f) {
    val height get() = gap + paint.textSize
}

private fun tileRows(line: GroupLine, f: CardFields): List<Row> = buildList {
    val room = TILE - 2 * PAD
    if (f.color && line.color.isNotBlank()) {
        val p = text(54f, INK, bold = true)
        while (p.measureText(line.color) + p.textSize * 0.9f > room && p.textSize > 34f) p.textSize -= 1f
        add(Row(line.color, p, dot = parseColorOr(line.colorHex), gap = 18f))
    }
    if (f.name && line.name.isNotBlank()) {
        val p = text(34f, GRAY)
        val wrapped = wrapToWidth(line.name, p, room)
        wrapped.take(2).forEachIndexed { i, part -> add(Row(if (i == 1 && wrapped.size > 2) part.dropLast(1) + "\u2026" else part, p)) }
    }
    if (f.code && line.code.isNotBlank()) wrapToWidth("Code: ${line.code}", text(34f, GRAY), room).forEach { add(Row(it, text(34f, GRAY))) }
    if (f.quantity) add(Row("Qty ${line.quantity}", text(40f, if (line.quantity > 1) PLUM else INK, bold = true)))
    if (f.price && line.price > 0) add(Row("Price: \u20B9${java.text.NumberFormat.getIntegerInstance(java.util.Locale("en", "IN")).format(line.price)}", text(34f, GRAY)))
}

private fun parseColorOr(hex: String): Int = try {
    Color.parseColor(if (hex.startsWith("#")) hex else "#$hex")
} catch (_: Exception) {
    Color.GRAY
}

/** The photo whole, never cropped, in the middle of [box]; a note where there is none. */
private fun drawPhoto(canvas: Canvas, file: File?, box: RectF) {
    canvas.drawRect(box, Paint().apply { color = CREAM })
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    file?.let { BitmapFactory.decodeFile(it.path, bounds) }
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= box.width()) sample *= 2
    val photo = file?.takeIf { bounds.outWidth > 0 }?.let { BitmapFactory.decodeFile(it.path, BitmapFactory.Options().apply { inSampleSize = sample }) }
    if (photo == null) {
        val p = text(40f, GRAY).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText("No photo", box.centerX(), box.centerY(), p)
        return
    }
    val scale = minOf(box.width() / photo.width, box.height() / photo.height)
    val w = photo.width * scale
    val h = photo.height * scale
    val into = RectF(box.centerX() - w / 2, box.centerY() - h / 2, box.centerX() + w / 2, box.centerY() + h / 2)
    canvas.drawBitmap(photo, null, into, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    photo.recycle()
}

/**
 * One card: the delivery details once at the top, then up to [GROUP_CARD_LINES] sarees in two columns.
 * [first] is the number of the first line, so the numbers match the message.
 */
private fun drawGroup(lines: List<GroupLine>, first: Int, total: Int, page: Int, pages: Int, delivery: List<String>, f: CardFields): Bitmap {
    val count = "$total items" + if (pages > 1) " \u00B7 Card $page of $pages" else ""
    val head = mutableListOf<Row>()
    head += Row(count, text(36f, PLUM, bold = true), gap = 0f)
    if (delivery.isNotEmpty()) {
        head += Row("Deliver to", text(46f, PLUM, bold = true), gap = 26f)
        delivery.forEach { value ->
            val strong = value.startsWith("Name:") || value.startsWith("Mobile:")
            val p = text(if (strong) 46f else 40f, INK, bold = strong)
            wrapToWidth(value, p, WIDTH - 2 * 48f).forEachIndexed { i, part -> head += Row(part, p, gap = if (i == 0) 18f else 10f) }
        }
    }
    val headHeight = 40f + head.sumOf { it.height.toDouble() }.toFloat() + 40f
    val rows = lines.map { tileRows(it, f) }
    val textHeight = rows.maxOf { list -> list.sumOf { it.height.toDouble() }.toFloat() } + 28f
    val tileHeight = PHOTO + textHeight
    val height = headHeight + 20f + ((lines.size + 1) / 2) * (tileHeight + GAP)

    val bitmap = Bitmap.createBitmap(WIDTH, height.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)
    canvas.drawRect(0f, 0f, WIDTH.toFloat(), headHeight, Paint().apply { color = CREAM })
    var y = 40f
    head.forEach {
        y += it.height
        canvas.drawText(it.text, 48f, y - it.paint.textSize * 0.15f, it.paint)
    }

    lines.forEachIndexed { i, line ->
        // An odd last tile sits in the middle.
        val x = if (i == lines.lastIndex && lines.size % 2 == 1) (WIDTH - TILE) / 2 else MARGIN + (i % 2) * (TILE + GAP)
        val top = headHeight + 20f + (i / 2) * (tileHeight + GAP)
        drawPhoto(canvas, line.photo, RectF(x, top, x + TILE, top + PHOTO))
        canvas.drawRect(x, top, x + TILE, top + tileHeight, Paint().apply { style = Paint.Style.STROKE; strokeWidth = 3f; color = EDGE })
        canvas.drawCircle(x + 46f, top + 46f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PLUM })
        canvas.drawText("${first + i}", x + 46f, top + 60f, text(40f, Color.WHITE, bold = true).apply { textAlign = Paint.Align.CENTER })
        var ly = top + PHOTO
        rows[i].forEach { row ->
            ly += row.height
            var lx = x + PAD
            val baseline = ly - row.paint.textSize * 0.15f
            if (row.dot != null) {
                val r = row.paint.textSize * 0.3f
                canvas.drawCircle(lx + r, baseline - row.paint.textSize * 0.33f, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = row.dot })
                lx += r * 2 + row.paint.textSize * 0.3f
            }
            canvas.drawText(row.text, lx, baseline, row.paint)
        }
    }
    return bitmap
}

/** The group cards of an order, saved in the same cache folder as the label cards. Call from a background thread. */
fun buildGroupCards(context: Context, lines: List<GroupLine>, delivery: List<String>, fields: CardFields, folder: String = "label_cards"): List<File> = synchronized(labelCardLock) {
    val dir = File(context.cacheDir, folder).also { it.mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val stamp = System.currentTimeMillis()
    val pages = lines.chunked(GROUP_CARD_LINES)
    pages.mapIndexed { page, part ->
        val card = drawGroup(part, page * GROUP_CARD_LINES + 1, lines.size, page + 1, pages.size, delivery, fields)
        val out = File(dir, "group_${stamp}_${page + 1}.jpg")
        FileOutputStream(out).use { card.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        card.recycle()
        out
    }
}
