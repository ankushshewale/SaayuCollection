package com.saayu.collection.ui.orders

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import com.saayu.collection.domain.Invoice
import com.saayu.collection.domain.InvoiceData
import com.saayu.collection.domain.InvoiceStyle
import com.saayu.collection.domain.Pricing
import com.saayu.collection.data.LogoStamp
import com.saayu.collection.ui.brand.CardType
import com.saayu.collection.domain.LogoChoice
import com.saayu.collection.domain.LogoLayout
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil

/** Draws an invoice with the Android canvas: the simple bill as a PNG image, the classic invoice as a PDF. */
object InvoiceRenderer {
    private val PLUM = 0xFF79051C.toInt()
    private val PLUM_DARK = 0xFF5A0414.toInt()
    private val SOFT = 0xFFF9EAEC.toInt()
    private val INK = 0xFF2A2A2A.toInt()
    private val GREY = 0xFF777777.toInt()
    private val LINE = 0xFFE4E4E4.toInt()

    private fun width(style: InvoiceStyle) = if (style == InvoiceStyle.SIMPLE) 360f else 595f

    private val IVORY = 0xFFFBF7F2.toInt()

    private fun CardType.paint(size: Float, color: Int = INK, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) this@paint.bold else this@paint.regular
        textAlign = align
    }

    /**
     * A block of text that never leaves its [width]: it wraps at spaces, and breaks a word too long for a
     * line. Its height beyond the first line is [extra], which is what a row has to grow by.
     */
    private class Cell(text: String, p: Paint, width: Float) {
        private val layout = StaticLayout.Builder.obtain(
            text, 0, text.length, TextPaint(p).apply { textAlign = Paint.Align.LEFT }, width.toInt().coerceAtLeast(1),
        ).build()
        val extra = if (text.isEmpty()) 0f else (layout.getLineBaseline(layout.lineCount - 1) - layout.getLineBaseline(0)).toFloat()

        /** Draws with the first line's baseline at [baseline]. */
        fun draw(c: Canvas, x: Float, baseline: Float) {
            c.save()
            c.translate(x, baseline - layout.getLineBaseline(0))
            layout.draw(c)
            c.restore()
        }
    }

    /** Where each column of the classic table starts and how wide it is; [qty], [price] and [amount] are right edges. */
    internal class Columns(
        val name: Float, val nameWidth: Float, val code: Float, val codeWidth: Float, val color: Float, val colorWidth: Float,
        val qty: Float, val price: Float, val amount: Float,
    )

    private const val GUTTER = 10f

    /** The number columns are as wide as their widest number; code and color get up to 90 each, the name the rest. */
    private fun CardType.columns(d: InvoiceData, left: Float, right: Float): Columns {
        val body = paint(12f)
        val head = paint(11f, bold = true)
        fun widest(title: String, values: List<String>) = ceil(maxOf(head.measureText(title), values.maxOfOrNull { body.measureText(it) } ?: 0f))
        val qtyW = widest("Qty", d.lines.map { "${it.quantity}" })
        val priceW = widest("Price", d.lines.map { rupees(it.unitPrice) })
        val amountW = widest("Amount", d.lines.map { rupees(it.total) })
        val codeW = widest("Code", d.lines.map { it.code }).coerceAtMost(90f)
        val colorW = widest("Color", d.lines.map { it.color }).coerceAtMost(90f)
        val amount = right - 8f
        val price = amount - amountW - GUTTER
        val qty = price - priceW - GUTTER
        val color = qty - qtyW - GUTTER - colorW
        val code = color - GUTTER - codeW
        val name = left + 8f
        return Columns(name, code - GUTTER - name, code, codeW, color, colorW, qty, price, amount)
    }

    internal fun classicColumns(context: Context, d: InvoiceData): Columns = CardType(context).columns(d, 36f, width(InvoiceStyle.CLASSIC) - 36f)

    private fun hline(c: Canvas, y: Float, x1: Float, x2: Float, dashed: Boolean = false, color: Int = LINE) {
        val p = Paint().apply {
            this.color = if (dashed) 0xFFBBBBBB.toInt() else color
            strokeWidth = 1f
            if (dashed) pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
        }
        c.drawLine(x1, y, x2, y, p)
    }

    private fun rupees(n: Int) = Pricing.rupees(n)

    private fun lineDetail(code: String, color: String) = listOf(code, color).filter { it.isNotBlank() }.joinToString(" \u00B7 ")

    /** The simple bill: one narrow block that reads well on a phone. Returns the height used. */
    /** The wordmark [width] units wide with its top left at ([left], [top]); returns its height. */
    private fun CardType.drawWordmark(c: Canvas, left: Float, top: Float, width: Float): Float {
        val height = width * wordmark.height / wordmark.width
        c.drawBitmap(wordmark, null, RectF(left, top, left + width, top + height), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
        return height
    }

    private fun CardType.drawSimple(c: Canvas, d: InvoiceData, w: Float): Float {
        val pad = 18f
        val right = w - pad
        var y = pad + 17f
        // The brand name is the approved artwork; any other name is written out.
        if (d.shopName == Invoice.SHOP_NAME) {
            val mark = 170f
            y = pad + drawWordmark(c, (w - mark) / 2, pad, mark)
        } else c.drawText(d.shopName, w / 2, y, paint(17f, PLUM, bold = true, align = Paint.Align.CENTER))
        val sub = listOf("Sarees", d.shopPhone).filter { it.isNotBlank() }.joinToString(" \u00B7 ")
        y += 16f
        c.drawText(sub, w / 2, y, paint(11f, GREY, align = Paint.Align.CENTER))
        y += 12f
        hline(c, y, pad, right, dashed = true)
        y += 17f
        c.drawText("Bill no. ${d.number}", pad, y, paint(12f, bold = true))
        c.drawText(d.date, right, y, paint(12f, align = Paint.Align.RIGHT))
        y += 9f
        hline(c, y, pad, right, dashed = true)
        y += 18f
        c.drawText("Billed to", pad, y, paint(11f, GREY))
        y += 16f
        val who = Cell(d.customerName, paint(14f, bold = true), w - 2 * pad)
        who.draw(c, pad, y)
        y += who.extra
        val contact = listOf(d.customerMobile, d.customerAddress).filter { it.isNotBlank() }.joinToString(" \u00B7 ")
        if (contact.isNotBlank()) {
            val block = Cell(contact, paint(11f, GREY), w - 2 * pad)
            y += 16f
            block.draw(c, pad, y)
            y += block.extra
        }
        y += 14f
        val name = paint(13f)
        val price = paint(13f, align = Paint.Align.RIGHT)
        val small = paint(11f, GREY)
        // The amounts keep a column of their own, as wide as the largest.
        val amounts = d.lines.maxOfOrNull { price.measureText(rupees(it.total)) } ?: 0f
        val room = w - 2 * pad - amounts - GUTTER
        d.lines.forEach { l ->
            y += 14f
            val item = Cell(l.name, name, room)
            item.draw(c, pad, y)
            c.drawText(rupees(l.total), right, y, price)
            y += item.extra
            val detail = listOf(lineDetail(l.code, l.color), if (l.quantity > 1) "${l.quantity}\u00A0\u00D7\u00A0${rupees(l.unitPrice)}" else "")
                .filter { it.isNotBlank() }.joinToString(" \u00B7 ")
            if (detail.isNotBlank()) {
                y += 14f
                val under = Cell(detail, small, room)
                under.draw(c, pad, y)
                y += under.extra
            }
            y += 6f
        }
        y += 2f
        hline(c, y, pad, right, dashed = true)
        y += 18f
        if (d.discount > 0) {
            c.drawText("Subtotal", pad, y, paint(13f))
            c.drawText(rupees(d.subtotal), right, y, paint(13f, align = Paint.Align.RIGHT))
            y += 17f
            c.drawText("Discount", pad, y, paint(13f))
            c.drawText("\u2212" + rupees(d.discount), right, y, paint(13f, align = Paint.Align.RIGHT))
            y += 17f
        }
        c.drawText("Total", pad, y, paint(13f))
        c.drawText(rupees(d.total), right, y, paint(13f, align = Paint.Align.RIGHT))
        y += 17f
        c.drawText("Paid", pad, y, paint(13f))
        c.drawText(rupees(d.paid), right, y, paint(13f, align = Paint.Align.RIGHT))
        y += 21f
        val due = if (d.balance > 0) "Balance due" else "Paid in full"
        c.drawText(due, pad, y, paint(15f, PLUM, bold = true))
        if (d.balance > 0) c.drawText(rupees(d.balance), right, y, paint(15f, PLUM, bold = true, align = Paint.Align.RIGHT))
        y += 26f
        c.drawText("Thank you for shopping with us", w / 2, y, paint(11f, GREY, align = Paint.Align.CENTER))
        return y + pad
    }

    /** The classic invoice: A4 width with a plum header and a table. Returns the height used. */
    private fun CardType.drawClassic(c: Canvas, d: InvoiceData, w: Float): Float {
        val pad = 36f
        val right = w - pad
        val band = Paint().apply { color = PLUM }
        val sub = listOf("Sarees", d.shopAddress, d.shopPhone).filter { it.isNotBlank() }.joinToString(" \u00B7 ")
        val under = Cell(sub, paint(11f, Color.WHITE), w - 2 * pad)
        // A long address takes more lines, and the band and everything under it moves down by as much.
        val more = under.extra
        c.drawRect(0f, 0f, w, 76f + more, band)
        if (d.shopName == Invoice.SHOP_NAME) {
            // Burgundy lettering on the burgundy band would vanish, so it sits on ivory, as in dark mode.
            val mark = 112f
            val height = mark * wordmark.height / wordmark.width
            c.drawRoundRect(RectF(pad - 6f, 8f, pad + mark + 6f, 8f + height + 8f), 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = IVORY })
            drawWordmark(c, pad, 12f, mark)
        } else c.drawText(d.shopName, pad, 38f, paint(20f, Color.WHITE, bold = true))
        under.draw(c, pad, 68f)
        c.drawText("INVOICE", right, 46f, paint(22f, Color.WHITE, align = Paint.Align.RIGHT))

        var y = 108f + more
        c.drawText("Billed to", pad, y, paint(11f, GREY))
        c.drawText("Invoice no.", right, y, paint(11f, GREY, align = Paint.Align.RIGHT))
        y += 17f
        val who = Cell(d.customerName, paint(14f, bold = true), w * 0.55f)
        who.draw(c, pad, y)
        c.drawText(d.number, right, y, paint(14f, bold = true, align = Paint.Align.RIGHT))
        var left = y + 4f + who.extra
        val contact = listOf(d.customerMobile, d.customerAddress).filter { it.isNotBlank() }.joinToString("\n")
        if (contact.isNotBlank()) {
            val block = Cell(contact, paint(11f, GREY), w * 0.55f)
            block.draw(c, pad, left + 13f)
            left += 17f + block.extra
        }
        c.drawText("Date", right, y + 20f, paint(11f, GREY, align = Paint.Align.RIGHT))
        c.drawText(d.date, right, y + 36f, paint(13f, align = Paint.Align.RIGHT))
        y = maxOf(left, y + 42f) + 16f

        val col = columns(d, pad, right)
        c.drawRect(pad, y, right, y + 24f, Paint().apply { color = SOFT })
        val head = paint(11f, PLUM_DARK, bold = true)
        val headRight = paint(11f, PLUM_DARK, bold = true, align = Paint.Align.RIGHT)
        c.drawText("Item", col.name, y + 16f, head)
        c.drawText("Code", col.code, y + 16f, head)
        c.drawText("Color", col.color, y + 16f, head)
        c.drawText("Qty", col.qty, y + 16f, headRight)
        c.drawText("Price", col.price, y + 16f, headRight)
        c.drawText("Amount", col.amount, y + 16f, headRight)
        y += 24f
        val body = paint(12f)
        val bodyRight = paint(12f, align = Paint.Align.RIGHT)
        d.lines.forEach { l ->
            y += 20f
            val item = Cell(l.name, body, col.nameWidth)
            val code = Cell(l.code, body, col.codeWidth)
            val color = Cell(l.color, body, col.colorWidth)
            item.draw(c, col.name, y)
            code.draw(c, col.code, y)
            color.draw(c, col.color, y)
            c.drawText("${l.quantity}", col.qty, y, bodyRight)
            c.drawText(rupees(l.unitPrice), col.price, y, bodyRight)
            c.drawText(rupees(l.total), col.amount, y, bodyRight)
            y += maxOf(item.extra, code.extra, color.extra) + 8f
            hline(c, y, pad, right)
        }
        y += 24f
        val top = y
        // Payments on the left, totals on the right.
        var py = top
        if (d.payments.isNotEmpty()) {
            c.drawText("Payments", pad, py, paint(11f, GREY))
            d.payments.forEach { p ->
                py += 16f
                val paid = Cell("${p.date}  \u00B7  ${p.method}  \u00B7  ${rupees(p.amount)}", paint(11f), right - 170f - GUTTER - pad)
                paid.draw(c, pad, py)
                py += paid.extra
            }
        }
        val labelX = right - 170f
        if (d.discount > 0) {
            c.drawText("Subtotal", labelX, y, paint(12f, GREY))
            c.drawText(rupees(d.subtotal), right, y, bodyRight)
            y += 18f
            c.drawText("Discount", labelX, y, paint(12f, GREY))
            c.drawText("\u2212" + rupees(d.discount), right, y, bodyRight)
            y += 18f
        }
        c.drawText("Total", labelX, y, paint(12f, GREY))
        c.drawText(rupees(d.total), right, y, bodyRight)
        y += 18f
        c.drawText("Paid", labelX, y, paint(12f, GREY))
        c.drawText(rupees(d.paid), right, y, bodyRight)
        y += 8f
        hline(c, y, labelX, right, color = PLUM)
        y += 20f
        c.drawText(if (d.balance > 0) "Balance due" else "Paid in full", labelX, y, paint(14f, PLUM, bold = true))
        if (d.balance > 0) c.drawText(rupees(d.balance), right, y, paint(14f, PLUM, bold = true, align = Paint.Align.RIGHT))
        y = maxOf(y, py) + 36f

        c.drawRect(0f, y, w, y + 30f, Paint().apply { color = SOFT })
        c.drawText("Thank you for your purchase", w / 2, y + 19f, paint(11f, PLUM_DARK, align = Paint.Align.CENTER))
        return y + 30f
    }

    /** The logo goes in a band of its own above the header, so no name or amount is ever covered. */
    private fun CardType.draw(c: Canvas, d: InvoiceData, style: InvoiceStyle, stamp: LogoStamp?, logo: LogoChoice): Float {
        val w = width(style)
        var band = 0f
        if (stamp != null && logo.has(LOGO_KEY)) {
            val margin = LogoLayout.MARGIN * w
            val place = logo.placeFor(LOGO_KEY)
            val logoW = place.size * w
            val logoH = logoW * stamp.heightPerWidth(logo.shownForm, logo.background)
            // Whole units, so the invoice under it is drawn exactly as without a logo, not between pixels.
            band = ceil(logoH + 2 * margin)
            val left = margin + place.x * (w - 2 * margin - logoW)
            stamp.drawAt(c, RectF(left, margin, left + logoW, margin + logoH), logo)
        }
        c.save()
        c.translate(0f, band)
        val height = if (style == InvoiceStyle.SIMPLE) drawSimple(c, d, w) else drawClassic(c, d, w)
        c.restore()
        return band + height
    }

    const val LOGO_KEY = "invoice"

    /** The invoice as an image, twice as sharp as its layout size. Used for the preview and for the simple bill. */
    fun bitmap(context: Context, d: InvoiceData, style: InvoiceStyle, stamp: LogoStamp? = null, logo: LogoChoice = LogoChoice()): Bitmap =
        CardType(context).bitmap(d, style, stamp, logo)

    private fun CardType.bitmap(d: InvoiceData, style: InvoiceStyle, stamp: LogoStamp?, logo: LogoChoice): Bitmap {
        val scale = 2f
        val height = draw(Canvas(), d, style, stamp, logo)
        val bmp = Bitmap.createBitmap((width(style) * scale).toInt(), ceil(height * scale).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(scale, scale)
        c.drawColor(Color.WHITE)
        draw(c, d, style, stamp, logo)
        return bmp
    }

    /** Writes the invoice to a shareable file: PNG for the simple bill, PDF for the classic invoice. */
    fun export(context: Context, d: InvoiceData, style: InvoiceStyle, logo: LogoChoice = LogoChoice()): Pair<File, String> {
        val stamp = LogoStamp(context)
        val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val type = CardType(context)
        return if (style == InvoiceStyle.SIMPLE) {
            val file = File(dir, "Invoice-${d.number}.png")
            val bmp = type.bitmap(d, style, stamp, logo)
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            file to "image/png"
        } else {
            val file = File(dir, "Invoice-${d.number}.pdf")
            val height = type.draw(Canvas(), d, style, stamp, logo)
            val doc = PdfDocument()
            val page = doc.startPage(PdfDocument.PageInfo.Builder(width(style).toInt(), maxOf(842, ceil(height).toInt()), 1).create())
            page.canvas.drawColor(Color.WHITE)
            type.draw(page.canvas, d, style, stamp, logo)
            doc.finishPage(page)
            FileOutputStream(file).use { doc.writeTo(it) }
            doc.close()
            file to "application/pdf"
        }
    }
}
