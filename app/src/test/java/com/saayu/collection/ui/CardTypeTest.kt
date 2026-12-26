package com.saayu.collection.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.domain.CardFields
import com.saayu.collection.domain.Invoice
import com.saayu.collection.domain.InvoiceData
import com.saayu.collection.domain.InvoiceLine
import com.saayu.collection.domain.InvoicePayment
import com.saayu.collection.domain.InvoiceStyle
import com.saayu.collection.ui.brand.CardType
import com.saayu.collection.ui.orders.InvoiceRenderer
import com.saayu.collection.ui.sarees.CardSpec
import com.saayu.collection.ui.sarees.CardStyle
import com.saayu.collection.ui.sarees.GroupLine
import com.saayu.collection.ui.sarees.buildGroupCards
import com.saayu.collection.ui.sarees.buildLabelCards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CardTypeTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun width(face: Typeface) = Paint().apply { typeface = face; textSize = 100f }.measureText("Saayu Kanjivaram 1,299")

    /** Set CARD_SAMPLES to a folder to look at the made-up cards. */
    private fun keep(file: File, name: String) {
        System.getenv("CARD_SAMPLES")?.let { file.copyTo(File(it, "$name.${file.extension}"), overwrite = true) }
    }

    @Test fun cardsUseTheBundledFontInTwoWeights() {
        val type = CardType(context)
        assertNotEquals(width(Typeface.DEFAULT), width(type.regular), 0.5f)
        assertTrue(width(type.bold) > width(type.regular))
        assertTrue(type.wordmark.width > type.wordmark.height * 2)
    }

    private fun invoice(lines: List<InvoiceLine>) = InvoiceData(
        "SC-0042", "22 Dec 2026", Invoice.SHOP_NAME, "Demo Lane, Pune 411001", "9000000000", "आशा देशपांडे", "9000000001", "12 Demo Lane, Pune",
        lines, listOf(InvoicePayment("22 Dec 2026", "Bank transfer", 12000)),
    )

    private val longLine = InvoiceLine(
        "Kanjivaram Silk with Temple Border and Rich Pallu, Unstitched Blouse Piece", "KVPAITHANI2026SPECIALFESTIVE0001",
        "Peacock Blue with Antique Golden Zari Border", 12, 99999,
    )

    private fun dark(b: Bitmap, x: Int, y: Int) = Color.red(b.getPixel(x, y)) < 160

    /** The strips between the columns stay blank down the whole table, however long the words and numbers are. */
    @Test fun longDetailsNeverCrossIntoTheNextColumn() {
        val data = invoice(listOf(longLine, InvoiceLine("Cotton saree", "NC-1", "Red", 1, 800), longLine))
        val col = InvoiceRenderer.classicColumns(context, data)
        assertTrue("name column ${col.nameWidth}", col.nameWidth > 120f)
        val bmp = InvoiceRenderer.bitmap(context, data, InvoiceStyle.CLASSIC)
        // The table header is the first pale pink row in the left margin of the table.
        val top = (100 until bmp.height).first { bmp.getPixel(74, it) == Color.rgb(249, 234, 236) } + 50
        val totals = (top until bmp.height).first { y -> (72 until 76).none { dark(bmp, it, y) } && y > top + 300 }
        listOf(col.code - 5f, col.color - 5f, col.color + col.colorWidth + 5f).forEach { x ->
            (top until totals).forEach { y -> assertTrue("ink at $x, $y", !dark(bmp, (x * 2).toInt(), y)) }
        }
        val one = InvoiceRenderer.bitmap(context, invoice(listOf(InvoiceLine("Cotton saree", "NC-1", "Red", 1, 800))), InvoiceStyle.CLASSIC)
        assertTrue(bmp.height > one.height + 100)
    }

    @Test fun everyKindOfCardIsMadeAndTheOriginalIsUntouched() {
        val photo = File(context.filesDir, "sample.jpg")
        FileOutputStream(photo).use {
            Bitmap.createBitmap(1080, 1350, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(150, 20, 30)) }.compress(Bitmap.CompressFormat.JPEG, 90, it)
        }
        val before = photo.readBytes()
        val spec = CardSpec(
            photo, "Kanjivaram Silk with Temple Border and Rich Pallu", "KV-PAITHANI-2026", "Peacock Blue", "#14508C", 2, 1299,
            "आशा देशपांडे", "9000000000", "12 Demo Lane, near the old market, Shivaji Nagar", "Haveli", "Pune", "Maharashtra", "411001",
        )
        CardStyle.entries.forEach { style ->
            val card = buildLabelCards(context, listOf(spec), style, CardFields.ORDER_WHOLESALER.copy(price = true)).single()
            assertEquals(1080, BitmapFactory.decodeFile(card.path).width)
            keep(card, "label_${style.name.lowercase()}")
        }
        val lines = List(3) { GroupLine(photo, spec.name, spec.code, spec.color, spec.colorHex, it + 1, 1299) }
        keep(buildGroupCards(context, lines, listOf("Name: आशा देशपांडे", "Mobile: 9000000000", "Address: 12 Demo Lane"), CardFields.ORDER_WHOLESALER.copy(price = true)).single(), "group")
        val data = invoice(listOf(longLine, InvoiceLine("Cotton saree", "NC-1", "Red", 1, 800)))
        InvoiceStyle.entries.forEach { style ->
            val file = File(context.cacheDir, "invoice_${style.name}.png")
            FileOutputStream(file).use { InvoiceRenderer.bitmap(context, data, style).compress(Bitmap.CompressFormat.PNG, 100, it) }
            keep(file, "invoice_${style.name.lowercase()}")
        }
        val long = spec.copy(code = longLine.code, color = longLine.color)
        keep(buildLabelCards(context, listOf(long), CardStyle.WHOLESALER, CardFields.ORDER_WHOLESALER).single(), "label_long")
        keep(buildGroupCards(context, listOf(GroupLine(photo, longLine.name, longLine.code, longLine.color, "#14508C", 12, 99999), lines[0]), emptyList(), CardFields.ORDER_WHOLESALER).single(), "group_long")
        assertTrue(before.contentEquals(photo.readBytes()))
    }
}
