package com.saayu.collection.ui.orders

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.saayu.collection.domain.Invoice
import com.saayu.collection.domain.InvoiceData
import com.saayu.collection.domain.InvoiceStyle
import com.saayu.collection.domain.Pricing
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil

/** Draws an invoice with the Android canvas: the simple bill as a PNG image, the classic invoice as a PDF. */
object InvoiceRenderer {
    private val PLUM = 0xFF7A1F4B.toInt()
    private val PLUM_DARK = 0xFF5A1638.toInt()
    private val SOFT = 0xFFF6EAF0.toInt()
    private val INK = 0xFF2A2A2A.toInt()
    private val GREY = 0xFF777777.toInt()
    private val LINE = 0xFFE4E4E4.toInt()

    private fun width(style: InvoiceStyle) = if (style == InvoiceStyle.SIMPLE) 360f else 595f

    private fun paint(size: Float, color: Int = INK, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        textAlign = align
    }

    private fun fit(text: String, p: Paint, max: Float): String = TextUtils.ellipsize(text, TextPaint(p), max, TextUtils.TruncateAt.END).toString()

    /** Draws wrapped text and returns its height. */
    private fun wrapped(c: Canvas, text: String, x: Float, y: Float, maxWidth: Float, p: Paint): Float {
        if (text.isBlank()) return 0f
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, TextPaint(p), maxWidth.toInt()).build()
        c.save()
        c.translate(x, y)
        layout.draw(c)
        c.restore()
        return layout.height.toFloat()
    }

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
    private fun drawSimple(c: Canvas, d: InvoiceData, w: Float): Float {
        val pad = 18f
        val right = w - pad
        var y = pad + 17f
        c.drawText(d.shopName, w / 2, y, paint(17f, PLUM, bold = true, align = Paint.Align.CENTER))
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
        c.drawText(d.customerName, pad, y, paint(14f, bold = true))
        val contact = listOf(d.customerMobile, d.customerAddress).filter { it.isNotBlank() }.joinToString(" \u00B7 ")
        if (contact.isNotBlank()) y += 4f + wrapped(c, contact, pad, y + 2f, w - 2 * pad, paint(11f, GREY))
        y += 14f
        val name = paint(13f)
        val price = paint(13f, align = Paint.Align.RIGHT)
        val small = paint(11f, GREY)
        d.lines.forEach { l ->
            y += 14f
            c.drawText(fit(l.name, name, w - 2 * pad - 80f), pad, y, name)
            c.drawText(rupees(l.total), right, y, price)
            val detail = listOf(lineDetail(l.code, l.color), if (l.quantity > 1) "${l.quantity} \u00D7 ${rupees(l.unitPrice)}" else "")
                .filter { it.isNotBlank() }.joinToString(" \u00B7 ")
            if (detail.isNotBlank()) {
                y += 14f
                c.drawText(fit(detail, small, w - 2 * pad), pad, y, small)
            }
            y += 6f
        }
        y += 2f
        hline(c, y, pad, right, dashed = true)
        y += 18f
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
    private fun drawClassic(c: Canvas, d: InvoiceData, w: Float): Float {
        val pad = 36f
        val right = w - pad
        val band = Paint().apply { color = PLUM }
        c.drawRect(0f, 0f, w, 76f, band)
        c.drawText(d.shopName, pad, 38f, paint(20f, Color.WHITE, bold = true))
        val sub = listOf("Sarees", d.shopAddress, d.shopPhone).filter { it.isNotBlank() }.joinToString(" \u00B7 ")
        c.drawText(fit(sub, paint(11f), w * 0.6f), pad, 58f, paint(11f, Color.WHITE))
        c.drawText("INVOICE", right, 46f, paint(22f, Color.WHITE, align = Paint.Align.RIGHT))

        var y = 108f
        c.drawText("Billed to", pad, y, paint(11f, GREY))
        c.drawText("Invoice no.", right, y, paint(11f, GREY, align = Paint.Align.RIGHT))
        y += 17f
        c.drawText(fit(d.customerName, paint(14f, bold = true), w * 0.55f), pad, y, paint(14f, bold = true))
        c.drawText(d.number, right, y, paint(14f, bold = true, align = Paint.Align.RIGHT))
        var left = y + 4f
        left += wrapped(c, listOf(d.customerMobile, d.customerAddress).filter { it.isNotBlank() }.joinToString("\n"), pad, left + 2f, w * 0.55f, paint(11f, GREY))
        c.drawText("Date", right, y + 20f, paint(11f, GREY, align = Paint.Align.RIGHT))
        c.drawText(d.date, right, y + 36f, paint(13f, align = Paint.Align.RIGHT))
        y = maxOf(left, y + 42f) + 16f

        val cName = pad + 8f
        val cCode = pad + 215f
        val cColor = pad + 290f
        val cQty = pad + 395f
        val cPrice = pad + 455f
        c.drawRect(pad, y, right, y + 24f, Paint().apply { color = SOFT })
        val head = paint(11f, PLUM_DARK, bold = true)
        val headRight = paint(11f, PLUM_DARK, bold = true, align = Paint.Align.RIGHT)
        c.drawText("Item", cName, y + 16f, head)
        c.drawText("Code", cCode, y + 16f, head)
        c.drawText("Color", cColor, y + 16f, head)
        c.drawText("Qty", cQty, y + 16f, headRight)
        c.drawText("Price", cPrice, y + 16f, headRight)
        c.drawText("Amount", right - 8f, y + 16f, headRight)
        y += 24f
        val body = paint(12f)
        val bodyRight = paint(12f, align = Paint.Align.RIGHT)
        d.lines.forEach { l ->
            y += 20f
            c.drawText(fit(l.name, body, cCode - cName - 8f), cName, y, body)
            c.drawText(fit(l.code, body, cColor - cCode - 8f), cCode, y, body)
            c.drawText(fit(l.color, body, cQty - cColor - 40f), cColor, y, body)
            c.drawText("${l.quantity}", cQty, y, bodyRight)
            c.drawText(rupees(l.unitPrice), cPrice, y, bodyRight)
            c.drawText(rupees(l.total), right - 8f, y, bodyRight)
            y += 8f
            hline(c, y, pad, right)
        }
        y += 24f
        val top = y
        // Payments on the left, totals on the right.
        var py = top
        if (d.payments.isNotEmpty()) {
            c.drawText("Payments", pad, py, paint(11f, GREY))
            d.payments.take(6).forEach { p ->
                py += 16f
                c.drawText("${p.date}  \u00B7  ${p.method}  \u00B7  ${rupees(p.amount)}", pad, py, paint(11f))
            }
        }
        val labelX = right - 170f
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

    private fun draw(c: Canvas, d: InvoiceData, style: InvoiceStyle): Float =
        if (style == InvoiceStyle.SIMPLE) drawSimple(c, d, width(style)) else drawClassic(c, d, width(style))

    /** The invoice as an image, twice as sharp as its layout size. Used for the preview and for the simple bill. */
    fun bitmap(d: InvoiceData, style: InvoiceStyle): Bitmap {
        val scale = 2f
        val height = draw(Canvas(), d, style)
        val bmp = Bitmap.createBitmap((width(style) * scale).toInt(), ceil(height * scale).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(scale, scale)
        c.drawColor(Color.WHITE)
        draw(c, d, style)
        return bmp
    }

    /** Writes the invoice to a shareable file: PNG for the simple bill, PDF for the classic invoice. */
    fun export(context: Context, d: InvoiceData, style: InvoiceStyle): Pair<File, String> {
        val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        return if (style == InvoiceStyle.SIMPLE) {
            val file = File(dir, "Invoice-${d.number}.png")
            val bmp = bitmap(d, style)
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            file to "image/png"
        } else {
            val file = File(dir, "Invoice-${d.number}.pdf")
            val height = draw(Canvas(), d, style)
            val doc = PdfDocument()
            val page = doc.startPage(PdfDocument.PageInfo.Builder(width(style).toInt(), maxOf(842, ceil(height).toInt()), 1).create())
            page.canvas.drawColor(Color.WHITE)
            draw(page.canvas, d, style)
            doc.finishPage(page)
            FileOutputStream(file).use { doc.writeTo(it) }
            doc.close()
            file to "application/pdf"
        }
    }
}
