package com.saayu.collection.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.data.SettingsStore
import com.saayu.collection.domain.CardFields
import com.saayu.collection.ui.sarees.GroupLine
import com.saayu.collection.ui.sarees.buildGroupCards
import com.saayu.collection.ui.sarees.deliveryText
import com.saayu.collection.ui.sarees.wrapToWidth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GroupCardTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val fields = CardFields.ORDER_WHOLESALER

    /** A wide red photo, so a crop or a stretch would show. */
    private fun photo(): File = File(context.cacheDir, "wide.png").also { file ->
        val b = Bitmap.createBitmap(1000, 500, Bitmap.Config.ARGB_8888)
        Canvas(b).drawColor(android.graphics.Color.RED)
        file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun lines(count: Int, photo: File?) = (1..count).map { GroupLine(photo, "Demo saree $it", "SC-DEMO-$it", "Baby Pink", "#F4B9B2", if (it % 3 == 0) 2 else 1, 750) }

    private val address = deliveryText(fields, "Asha Demo", "9000000000", "Flat 12, " + "A very long sample lane name ".repeat(8), "Demo Taluka", "Demo City", "Demo State", "000000")

    private fun size(file: File) = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(file.path, it) }.let { it.outWidth to it.outHeight }

    @Test fun atMostFourLinesGoOnACard() {
        val red = photo()
        mapOf(2 to 1, 3 to 1, 4 to 1, 5 to 2, 6 to 2, 9 to 3).forEach { (count, cards) ->
            val built = buildGroupCards(context, lines(count, red), address, fields)
            assertEquals("$count lines", cards, built.size)
            assertTrue(built.all { it.exists() && size(it).first == 1080 })
        }
        // Three lines need a second row, as four do; a long address makes the card taller, never wider.
        val three = size(buildGroupCards(context, lines(3, red), address, fields).single())
        val four = size(buildGroupCards(context, lines(4, red), address, fields).single())
        assertEquals(three, four)
        val short = size(buildGroupCards(context, lines(4, red), listOf("Name: Asha Demo"), fields).single())
        assertTrue(four.second > short.second)
    }

    @Test fun thePhotoIsShownWholeAndAMissingOneKeepsItsLine() {
        val card = BitmapFactory.decodeFile(buildGroupCards(context, lines(2, photo()), emptyList(), fields).single().path)
        var top = -1
        var bottom = -1
        for (y in 0 until card.height) {
            val c = card.getPixel(280, y)
            if (android.graphics.Color.red(c) > 200 && android.graphics.Color.green(c) < 40) {
                if (top < 0) top = y
                bottom = y
            }
        }
        // 1000 by 500 fitted into a tile about 502 wide keeps its shape.
        assertTrue("height ${bottom - top}", bottom - top in 244..256)
        val missing = buildGroupCards(context, lines(2, null) + lines(1, File(context.cacheDir, "gone.jpg")), address, fields)
        assertEquals(1, missing.size)
    }

    @Test fun longWordsBreakInsteadOfRunningOff() {
        val p = Paint().apply { textSize = 40f }
        val parts = wrapToWidth("Address: " + "X".repeat(200), p, 500f)
        assertTrue(parts.size > 2 && parts.all { p.measureText(it) <= 500f })
    }

    @Test fun separateIsTheFirstChoiceAndItIsRemembered() {
        assertFalse(SettingsStore(context).groupWholesalerCards)
        SettingsStore(context).groupWholesalerCards = true
        assertTrue(SettingsStore(context).groupWholesalerCards)
    }
}
