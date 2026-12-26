package com.saayu.collection.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.unit.IntSize
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoLoadTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = PhotoStore(context)

    private fun photo(width: Int, height: Int): String {
        val path = "photos/${UUID.randomUUID()}.jpg"
        val b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(20, 120, 60)) }
        File(context.filesDir, path).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        return path
    }

    @Test fun aBoxGetsJustEnoughPixelsToCoverItAndTheFileStays() = runBlocking {
        val path = photo(960, 1280)
        val before = store.file(path).readBytes()
        val small = store.load(path, 600, IntSize(264, 330))!!
        assertEquals(264 to 352, small.width to small.height)
        val wide = store.load(photo(1280, 640), 600, IntSize(264, 330))!!
        assertEquals(660 to 330, wide.width to wide.height)
        assertArrayEquals(before, store.file(path).readBytes())
    }

    @Test fun aSmallPhotoIsNotEnlargedAndOtherSizesLoadAsBefore() = runBlocking {
        val tiny = store.load(photo(120, 160), 600, IntSize(264, 330))!!
        assertEquals(120 to 160, tiny.width to tiny.height)
        val usual = store.load(photo(960, 1280), 600)!!
        assertEquals(480 to 640, usual.width to usual.height)
    }

    @Test fun whatWasLoadedIsFoundAgainUntilThePhotoIsDeleted() = runBlocking {
        val path = photo(960, 1280)
        val box = IntSize(264, 330)
        assertNull(store.cached(path, 600, box))
        val loaded = store.load(path, 600, box)
        assertSame(loaded, store.cached(path, 600, box))
        assertNull(store.cached(path, 600))
        store.delete(path)
        assertNull(store.cached(path, 600, box))
        assertNull(store.load(path, 600, box))
    }
}
