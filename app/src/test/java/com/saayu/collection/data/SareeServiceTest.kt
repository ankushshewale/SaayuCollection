package com.saayu.collection.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SareeServiceTest {
    private lateinit var db: AppDatabase
    private lateinit var photos: PhotoStore
    private lateinit var uploads: WebUploads
    private lateinit var service: SareeService
    private var w1 = 0L
    private var w2 = 0L

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = InMemoryDatabaseTest.newDb()
        photos = PhotoStore(context)
        uploads = WebUploads(context)
        service = SareeService(db, photos, VideoStore(context), uploads)
        w1 = db.wholesalerDao().insert(Wholesaler(name = "Mauli Textiles"))
        w2 = db.wholesalerDao().insert(Wholesaler(name = "Rani Silks"))
    }

    @After fun tearDown() = db.close()

    private fun photoFile(): String {
        val path = "photos/${UUID.randomUUID()}.jpg"
        val f = photos.file(path)
        f.parentFile?.mkdirs()
        f.writeBytes(byteArrayOf(1, 2, 3))
        uploads.add(path)
        return path
    }

    private fun draft(id: Long = 0, w: Long = w1, name: String = "Georgette", code: String = "VK1", price: Int? = 799, paths: List<String> = emptyList(), colors: List<ColorDraft> = emptyList()) =
        SareeDraft(id, w, name, code, price, 200, SareeStatus.AVAILABLE, "notes", paths, colors)

    private suspend fun saved(d: SareeDraft): Long = (service.save(d) as SaveResult.Saved).id

    @Test fun editsNeverChangeTheAddedDate() = runBlocking {
        val id = saved(draft())
        val added = 1_600_000_000_000L
        db.sareeDao().update(db.sareeDao().get(id)!!.copy(createdAt = added))
        saved(draft(id = id, name = "Renamed", price = 900, paths = listOf(photoFile())))
        service.setStatus(id, SareeStatus.NOT_POSTED)
        service.logPosted(setOf(id))
        service.setStatus(id, SareeStatus.SOLD_OUT)
        val after = db.sareeDao().get(id)!!
        assertEquals("Renamed", after.name)
        assertEquals(added, after.createdAt)
    }

    @Test fun refusesWhatIsMissing() = runBlocking {
        assertEquals(SaveResult.Invalid("Choose a wholesaler"), service.save(draft(w = 0)))
        assertEquals(SaveResult.Invalid("Choose a wholesaler"), service.save(draft(w = 999)))
        assertEquals(SaveResult.Invalid("Enter the saree name"), service.save(draft(name = "  ")))
        assertEquals(SaveResult.Invalid("Enter the wholesale price"), service.save(draft(price = null)))
        assertEquals(0, db.sareeDao().getAll(0).size)
    }

    @Test fun codeMustBeUniquePerWholesalerIgnoringCase() = runBlocking {
        saved(draft(code = "VK1"))
        assertTrue(service.save(draft(code = "vk1")) is SaveResult.Invalid)
        assertTrue(service.save(draft(w = w2, code = "VK1")) is SaveResult.Saved)
        // the saree itself may keep its code when edited
        val id = db.sareeDao().getAll(w1).first().id
        assertTrue(service.save(draft(id = id, code = "VK1", name = "Renamed")) is SaveResult.Saved)
        // blank codes never clash
        assertTrue(service.save(draft(code = "")) is SaveResult.Saved)
        assertTrue(service.save(draft(code = "")) is SaveResult.Saved)
    }

    @Test fun savesPhotosInOrderWithColorsAndForgetsPendingUpload() = runBlocking {
        val a = photoFile(); val b = photoFile()
        val id = saved(draft(paths = listOf(b, a), colors = listOf(ColorDraft("Teal", "#0F6B73", ColorSource.SUGGESTED, a), ColorDraft("Gold", "", ColorSource.TYPED, ""))))
        val full = service.full(id)!!
        assertEquals(listOf(b, a), full.photos.map { it.filePath })
        assertEquals(listOf("Teal", "Gold"), full.colors.map { it.colorName })
        assertFalse(uploads.isPending(a))
        assertEquals(b, service.cards(0).single().coverPath)
        assertEquals(2, service.cards(0).single().photoCount)
    }

    @Test fun refusesAPhotoThatIsNotOnThePhone() = runBlocking {
        val r = service.save(draft(paths = listOf("photos/${UUID.randomUUID()}.jpg")))
        assertTrue(r is SaveResult.Invalid)
        val evil = service.save(draft(paths = listOf("../databases/saayu.db")))
        assertTrue(evil is SaveResult.Invalid)
        assertEquals(0, db.sareeDao().getAll(0).size)
    }

    @Test fun refusesAColorOnAPhotoThatIsNotOnTheSaree() = runBlocking {
        val a = photoFile()
        assertTrue(service.save(draft(paths = listOf(a), colors = listOf(ColorDraft("Teal", "", ColorSource.TYPED, "photos/${UUID.randomUUID()}.jpg")))) is SaveResult.Invalid)
    }

    @Test fun editRemovesDroppedPhotoFileAndReorders() = runBlocking {
        val a = photoFile(); val b = photoFile(); val c = photoFile()
        val id = saved(draft(paths = listOf(a, b)))
        saved(draft(id = id, paths = listOf(c, b)))
        assertEquals(listOf(c, b), service.full(id)!!.photos.map { it.filePath })
        assertFalse(photos.file(a).exists())
        assertTrue(photos.file(b).exists())
        assertEquals(1, db.sareeDao().getAll(0).size)
    }

    @Test fun staleRevIsRefusedAndNothingChanges() = runBlocking {
        val id = saved(draft())
        val rev = service.full(id)!!.rev
        assertTrue(service.save(draft(id = id, name = "Changed on phone"), null) is SaveResult.Saved)
        assertEquals(SaveResult.Conflict, service.save(draft(id = id, name = "From laptop"), rev))
        assertEquals("Changed on phone", service.full(id)!!.saree.name)
        val fresh = service.full(id)!!.rev
        assertTrue(service.save(draft(id = id, name = "From laptop"), fresh) is SaveResult.Saved)
        assertEquals("From laptop", service.full(id)!!.saree.name)
    }

    @Test fun editingADeletedSareeSaysSo() = runBlocking {
        val id = saved(draft())
        service.delete(id)
        assertEquals(SaveResult.Invalid("This saree was deleted"), service.save(draft(id = id)))
    }

    @Test fun deleteRemovesRowsAndFiles() = runBlocking {
        val a = photoFile()
        val id = saved(draft(paths = listOf(a), colors = listOf(ColorDraft("Teal", "", ColorSource.TYPED, a))))
        assertTrue(service.delete(id))
        assertNull(service.full(id))
        assertFalse(photos.file(a).exists())
        assertEquals(0, db.sareePhotoDao().getAll().size)
        assertEquals(0, db.sareeColorDao().getAll().size)
        assertFalse(service.delete(id))
    }

    @Test fun markSoldAndStatus() = runBlocking {
        val x = saved(draft(code = "A")); val y = saved(draft(code = "B"))
        assertEquals(2, service.markSold(setOf(x, y, 12345)))
        assertEquals(SareeStatus.SOLD_OUT, service.full(x)!!.saree.status)
        service.setStatus(x, SareeStatus.AVAILABLE)
        assertEquals(SareeStatus.AVAILABLE, service.full(x)!!.saree.status)
    }

    @Test fun copyGivesTheNewSareeItsOwnPhotoFiles() = runBlocking {
        val a = photoFile()
        val id = saved(draft(code = "VK1", paths = listOf(a), colors = listOf(ColorDraft("Teal", "", ColorSource.SUGGESTED, a))))
        val (copyId, err) = service.copyTo(id, w2, "RS9", 650, 150)
        assertNull(err)
        val copy = service.full(copyId!!)!!
        assertEquals(w2, copy.saree.wholesalerId)
        assertEquals(800, copy.saree.sellingPrice)
        assertEquals(SareeStatus.NOT_POSTED, copy.saree.status)
        val newPath = copy.photos.single().filePath
        assertTrue(newPath != a && photos.file(newPath).exists())
        assertEquals(newPath, copy.colors.single().photoPath)
        // deleting the original keeps the copy's file
        service.delete(id)
        assertTrue(photos.file(newPath).exists())
        assertNotNull(service.full(copyId))
    }

    @Test fun copyRefusesBadInput() = runBlocking {
        val id = saved(draft(code = "VK1"))
        assertEquals("Enter the wholesale price from Rani Silks", service.copyTo(id, w2, "X", 0, 100).second)
        saved(draft(w = w2, code = "TAKEN"))
        assertTrue(service.copyTo(id, w2, "taken", 500, 100).second!!.contains("already has"))
        assertEquals("Choose the wholesaler to copy to", service.copyTo(id, 0, "X", 500, 100).second)
    }

    @Test fun discardAndSweepOnlyTouchUnusedUploads() = runBlocking {
        val used = photoFile(); val lost = photoFile(); val old = photoFile()
        saved(draft(paths = listOf(used)))
        service.discardUpload(lost)
        assertFalse(photos.file(lost).exists())
        service.discardUpload(used) // saved, no longer pending: untouched
        assertTrue(photos.file(used).exists())
        uploads.add(old, now = 0)
        service.sweepUploads(now = 25L * 60 * 60 * 1000)
        assertFalse(photos.file(old).exists())
        assertTrue(photos.file(used).exists())
    }

    @Test fun cardsListColorsOncePerNameAndFilterByWholesaler() = runBlocking {
        saved(draft(code = "A", colors = listOf(ColorDraft("Teal", "", ColorSource.TYPED), ColorDraft("Teal", "", ColorSource.TYPED), ColorDraft("Gold", "", ColorSource.TYPED))))
        saved(draft(w = w2, code = "B"))
        assertEquals(2, service.cards(0).size)
        assertEquals(1, service.cards(w1).size)
        assertEquals(listOf("Teal", "Gold"), service.cards(w1).single().colorNames)
    }
}
