package com.saayu.collection.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.data.LogoStamp
import com.saayu.collection.domain.CardFields
import com.saayu.collection.domain.InvoiceData
import com.saayu.collection.domain.InvoiceStyle
import com.saayu.collection.domain.LogoBackground
import com.saayu.collection.domain.LogoChoice
import com.saayu.collection.domain.LogoLayout
import com.saayu.collection.domain.LogoPlace
import com.saayu.collection.ui.orders.InvoiceRenderer
import com.saayu.collection.ui.sarees.CardSpec
import com.saayu.collection.ui.sarees.CardStyle
import com.saayu.collection.ui.sarees.GroupLine
import com.saayu.collection.ui.sarees.buildGroupCards
import com.saayu.collection.ui.sarees.buildLabelCards
import com.saayu.collection.ui.sarees.withLogo
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/** What actually goes out with the logo on, checked pixel by pixel for each kind of picture. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LogoOutputTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val stamp = LogoStamp(context)
    private val green = Color.rgb(20, 120, 60)
    private val on = LogoChoice(on = true)

    private fun photo(name: String, w: Int = 800, h: Int = 1000): File = File(context.cacheDir, "$name.png").also { f ->
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(green) }
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun read(file: File) = BitmapFactory.decodeFile(file.path)

    /** The box around every pixel that is not the same in both, allowing for JPEG noise. */
    private fun changed(a: Bitmap, b: Bitmap, height: Int = a.height): IntArray? {
        var l = Int.MAX_VALUE
        var t = Int.MAX_VALUE
        var r = -1
        var bottom = -1
        for (y in 0 until height) for (x in 0 until a.width) {
            val p = a.getPixel(x, y)
            val q = b.getPixel(x, y)
            if (abs(Color.red(p) - Color.red(q)) > 12 || abs(Color.green(p) - Color.green(q)) > 12 || abs(Color.blue(p) - Color.blue(q)) > 12) {
                l = minOf(l, x); t = minOf(t, y); r = maxOf(r, x); bottom = maxOf(bottom, y)
            }
        }
        return if (r < 0) null else intArrayOf(l, t, r + 1, bottom + 1)
    }

    @Test fun thePlateIsDrawnExactlyWhereAndAsLargeAsChosen() {
        val source = photo("place")
        for (place in listOf(LogoPlace(0f, 0f, 0.12f), LogoPlace(0.5f, 0.5f, 0.26f), LogoPlace(1f, 1f, 0.45f), LogoPlace(1f, 0f, 0.3f))) {
            val choice = on.copy(place = place)
            val out = read(stamp.copy(source, choice, "a", File(context.cacheDir, "o"), "p"))
            val want = LogoLayout.rect(800f, 1000f, stamp.heightPerWidth(choice.shownForm, choice.background), place)
            val got = changed(read(source), out)!!
            // The soft shadow may reach a little beyond the plate.
            val slack = (want.width * 0.04f).toInt() + 2
            assertTrue("$place left ${got[0]} ${want.left}", abs(got[0] - want.left) <= slack)
            assertTrue("$place top ${got[1]} ${want.top}", abs(got[1] - want.top) <= slack)
            assertTrue("$place right ${got[2]} ${want.left + want.width}", abs(got[2] - (want.left + want.width)) <= slack)
            assertTrue("$place bottom ${got[3]} ${want.top + want.height}", abs(got[3] - (want.top + want.height)) <= slack)
            assertTrue("never cut off", got[0] >= 0 && got[1] >= 0 && got[2] <= 800 && got[3] <= 1000)
        }
    }

    @Test fun onlyTickedPicturesGetItAndOriginalsStayByteForByte() {
        val files = listOf(photo("s1"), photo("s2"), photo("s3"))
        val before = files.map { it.readBytes() }
        assertSame(files, withLogo(context, files, LogoChoice(), "logo_test"))
        assertSame(files, withLogo(context, files, on.copy(selected = emptySet()), "logo_test"))
        val out = withLogo(context, files, on.copy(selected = setOf(files[1].path)), "logo_test")
        assertEquals(3, out.size)
        assertSame(files[0], out[0])
        assertNotEquals(files[1].path, out[1].path)
        assertSame(files[2], out[2])
        files.forEachIndexed { i, f -> assertArrayEquals(before[i], f.readBytes()) }
    }

    @Test fun thePhoneCopyAndTheLaptopDownloadAreTheSamePicture() {
        val source = photo("same")
        for (background in LogoBackground.entries) {
            val choice = on.copy(background = background)
            val phone = stamp.copy(source, choice, "a", File(context.cacheDir, "o"), "same_${background.key}").readBytes()
            assertArrayEquals(phone, stamp.bytes(source, choice, "a"))
            assertArrayEquals(
                stamp.copy(source, choice, "a", File(context.cacheDir, "o"), "parcel_${background.key}", parcel = true).readBytes(),
                stamp.bytes(source, choice, "a", parcel = true),
            )
        }
    }

    @Test fun aLabelCardKeepsItsLabelStripUntouched() {
        val source = photo("label")
        val spec = listOf(CardSpec(source, "Demo saree", "D-1", "Green", "#14783C"))
        val plain = read(buildLabelCards(context, spec, CardStyle.CUSTOMER, CardFields.SAREE, "plain_cards").single())
        val marked = read(buildLabelCards(context, spec, CardStyle.CUSTOMER, CardFields.SAREE, "marked_cards", on).single())
        assertEquals(plain.height, marked.height)
        val box = changed(plain, marked)!!
        assertTrue("on the photo, above the strip: ${box.toList()}", box[3] <= 1000)
        assertTrue("bottom right", box[0] > 400 && box[1] > 500)
    }

    @Test fun aGroupCardKeepsItsAddressAndNumbers() {
        val source = photo("group")
        val lines = (1..2).map { GroupLine(source, "Demo saree $it", "D-$it", "Green", "#14783C", 1, 500) }
        val address = listOf("Name: Asha Demo", "Mobile: 9000000000")
        val plain = read(buildGroupCards(context, lines, address, CardFields.ORDER_WHOLESALER, "plain_group").single())
        val marked = read(buildGroupCards(context, lines, address, CardFields.ORDER_WHOLESALER, "marked_group", on).single())
        assertEquals(plain.width to plain.height, marked.width to marked.height)
        val box = changed(plain, marked)!!
        // Each tile starts with its number; the logo stays in the lower part of the photos.
        var photoTop = 0
        while (!(Color.green(plain.getPixel(plain.width / 4, photoTop)) in 100..140 && Color.red(plain.getPixel(plain.width / 4, photoTop)) < 40)) photoTop++
        assertTrue("below the number circles: ${box.toList()} $photoTop", box[1] > photoTop + 150)
        assertTrue("inside the photos", box[3] <= photoTop + 560)
    }

    @Test fun anInvoiceOnlyGrowsByTheLogoBand() {
        val data = InvoiceData("SC-1", "1 Jan 2027", "Demo Shop", "9000000000", "Demo Lane", "Asha Demo", "9000000000", "Demo Town", emptyList(), emptyList())
        for (style in InvoiceStyle.entries) {
            val plain = InvoiceRenderer.bitmap(context, data, style)
            val marked = InvoiceRenderer.bitmap(context, data, style, stamp, on)
            val band = marked.height - plain.height
            assertTrue("$style band $band", band > 0)
            val below = Bitmap.createBitmap(marked, 0, band, plain.width, plain.height)
            assertEquals("$style: nothing under the band is covered", null, changed(plain, below)?.toList())
            assertSame(plain.config, InvoiceRenderer.bitmap(context, data, style, stamp, LogoChoice()).config)
            assertEquals(plain.height, InvoiceRenderer.bitmap(context, data, style, stamp, LogoChoice()).height)
        }
    }

    @Test fun aParcelLogoPutOnThePhotoSitsAtTheBottomWhateverHeightWasRemembered() {
        val source = photo("parcel_low")
        val choice = on.copy(below = false, place = LogoPlace(1f, 0f, 0.26f))
        val box = changed(read(source), read(stamp.copy(source, choice, "a", File(context.cacheDir, "o"), "low", parcel = true)))!!
        assertTrue("at the bottom, clear of the label's top: ${box.toList()}", box[1] > 500)
    }

    @Test fun aParcelPreviewIsSmallAndLooksLikeTheCopy() {
        val source = photo("parcel_big", 4000, 3000)
        for (below in listOf(true, false)) {
            val choice = on.copy(below = below)
            val preview = stamp.parcel(source, choice, "a", most = 1280)!!
            assertTrue("${preview.width}", preview.width in 640..1280)
            val full = stamp.parcel(source, choice, "a")!!
            assertEquals(full.height.toFloat() / full.width, preview.height.toFloat() / preview.width, 0.01f)
        }
    }

    @Test fun aGroupCardLogoNeverSitsUnderTheNumber() {
        val source = photo("tile", 750, 1000)
        val lines = (1..2).map { GroupLine(source, "Demo saree $it", "D-$it", "Green", "#14783C", 1, 500) }
        val plain = read(buildGroupCards(context, lines, emptyList(), CardFields.ORDER_WHOLESALER, "plain_tl").single())
        val topLeft = on.copy(place = LogoPlace(0f, 0f, 0.26f))
        val marked = read(buildGroupCards(context, lines, emptyList(), CardFields.ORDER_WHOLESALER, "marked_tl", topLeft).single())
        var photoTop = 0
        while (!(Color.green(plain.getPixel(plain.width / 4, photoTop)) in 100..140 && Color.red(plain.getPixel(plain.width / 4, photoTop)) < 40)) photoTop++
        val box = changed(plain, marked)!!
        // The number circle reaches 72 pixels down from just under the top of the photo.
        assertTrue("below the number: ${box.toList()} $photoTop", box[1] >= photoTop + 74)
    }
}
