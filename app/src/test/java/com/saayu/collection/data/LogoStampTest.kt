package com.saayu.collection.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.domain.LogoBackground
import com.saayu.collection.domain.LogoChoice
import com.saayu.collection.domain.LogoForm
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
class LogoStampTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val stamp = LogoStamp(context)
    private val on = LogoChoice(on = true)

    private fun photo(): File = File(context.cacheDir, "logo-source.jpg").also { f ->
        val b = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(20, 120, 60)) }
        f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
    }

    private fun read(bytes: ByteArray) = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    private fun near(a: Int, b: Int) = listOf(Color.red(a) - Color.red(b), Color.green(a) - Color.green(b), Color.blue(a) - Color.blue(b)).all { it in -8..8 }

    @Test fun nothingChangesWhenOffOrNotTicked() {
        val source = photo()
        val dir = File(context.cacheDir, "out")
        assertSame(source, stamp.copy(source, LogoChoice(), "a", dir, "x"))
        assertSame(source, stamp.copy(source, on.copy(selected = setOf("b")), "a", dir, "x"))
        assertNull(stamp.bytes(source, LogoChoice(), "a"))
    }

    @Test fun everyLookIsDrawnOnACopyAndTheOriginalStays() {
        val source = photo()
        val before = source.readBytes()
        for (form in LogoForm.entries) for (background in LogoBackground.entries) {
            val out = read(stamp.bytes(source, on.copy(form = form, background = background), "a")!!)
            assertEquals(600, out.width)
            assertEquals(800, out.height)
            val green = out.getPixel(20, 20)
            assertTrue("$form $background corner", near(green, Color.rgb(20, 120, 60)))
            // Somewhere in the bottom right, where the logo starts, the picture is different.
            val changed = (450 until 580 step 4).any { x -> (650 until 780 step 4).any { y -> !near(out.getPixel(x, y), green) } }
            assertTrue("$form $background drew nothing", changed)
        }
        assertArrayEquals(before, source.readBytes())
    }

    @Test fun aParcelStripSitsUnderThePhotoUnlessAskedOntoIt() {
        val source = photo()
        val below = read(stamp.bytes(source, on, "a", parcel = true)!!)
        assertTrue(below.height > 800)
        assertTrue(near(below.getPixel(580, 780), Color.rgb(20, 120, 60)))
        assertEquals(800, read(stamp.bytes(source, on.copy(below = false), "a", parcel = true)!!).height)
    }
}
