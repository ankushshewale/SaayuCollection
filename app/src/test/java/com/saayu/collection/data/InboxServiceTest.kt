package com.saayu.collection.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InboxServiceTest {
    private lateinit var db: AppDatabase
    private lateinit var photos: PhotoStore
    private lateinit var sarees: SareeService
    private lateinit var inbox: InboxService
    private var wholesaler = 0L

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = InMemoryDatabaseTest.newDb()
        photos = PhotoStore(context)
        val videos = VideoStore(context)
        sarees = SareeService(db, photos, videos, WebUploads(context))
        inbox = InboxService(db, photos, videos, sarees)
        wholesaler = db.wholesalerDao().insert(Wholesaler(name = "Mauli Textiles"))
    }

    @After fun tearDown() = db.close()

    private fun jpeg(color: Int): ByteArray {
        val b = Bitmap.createBitmap(40, 60, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private suspend fun share(vararg colors: Int, text: String = ""): Long {
        val id = inbox.startShare(colors.size)
        inbox.addText(id, text)
        colors.forEach { assertEquals(AddOutcome.ADDED, inbox.addPhoto(id, jpeg(it))) }
        return id
    }

    private suspend fun draft(vararg colors: Int, text: String = "New price 799"): Long {
        val id = share(*colors, text = text)
        assertEquals(InboxResult.Ok(id), inbox.keepAsNewDraft(id))
        return id
    }

    private suspend fun d(id: Long) = db.inboxDao().draft(id)!!
    private suspend fun photosOf(id: Long) = db.inboxDao().items(id).filter { it.type == InboxItemType.PHOTO }

    private fun fields(name: String = "Plum Georgette", price: Int? = 799, margin: Int? = 200, w: Long = wholesaler, code: String = "", labels: Map<Long, String> = emptyMap()) =
        InboxFields(w, name, code, "Fabric: Georgette", price, margin, labels)

    private suspend fun ready(id: Long, f: InboxFields = fields()) {
        assertEquals(InboxResult.Ok(id), inbox.saveFields(id, f, null, review = false))
        assertEquals(InboxResult.Ok(id), inbox.markReady(id, null))
    }

    @Test fun separateSharesJoinOneDraftWithoutRepeats() = runBlocking {
        val id = draft(Color.RED, text = "Georgette saree")
        val second = share(Color.RED, Color.BLUE, text = "Georgette saree")
        assertEquals(InboxResult.Ok(id), inbox.addToDraft(second, id))
        assertEquals(2, photosOf(id).size)
        assertEquals(1, db.inboxDao().items(id).count { it.type == InboxItemType.TEXT })
        assertNull(db.inboxDao().draft(second))
        assertTrue(photosOf(id).all { photos.file(it.filePath).isFile })
        assertEquals(2, photos.file("photos").listFiles()!!.count { f -> db.inboxDao().countPath("photos/${f.name}") == 1 })
    }

    @Test fun aSharedRepeatOnAnotherDraftWarnsButIsKept() = runBlocking {
        val first = draft(Color.RED)
        val other = draft(Color.RED)
        assertEquals(1, photosOf(other).size)
        assertEquals(listOf(first), inbox.warnings(other).samePhotoElsewhere.values.single())
    }

    @Test fun anUnreadableFileIsCountedAsMissing() = runBlocking {
        val id = inbox.startShare(2)
        inbox.addPhoto(id, jpeg(Color.RED))
        assertEquals(AddOutcome.UNREADABLE, inbox.addPhoto(id, byteArrayOf(1, 2, 3)))
        assertEquals(1, d(id).missingCount)
    }

    @Test fun readyGoesBackToCollectingOnNewContentAndPhoneEditsButNotOnLaptopReview() = runBlocking {
        val id = draft(Color.RED, Color.BLUE)
        ready(id)
        inbox.saveFields(id, fields(), null, review = false)
        assertEquals("no change keeps Ready", InboxState.READY, d(id).state)
        inbox.saveFields(id, fields(name = "Reviewed"), null, review = true)
        inbox.removeItem(id, photosOf(id).last().id, null, review = true)
        assertEquals(InboxState.READY, d(id).state)
        inbox.saveFields(id, fields(price = 800), null, review = false)
        assertEquals(InboxState.COLLECTING, d(id).state)
        inbox.markReady(id, null)
        inbox.addToDraft(share(Color.GREEN), id)
        assertEquals(InboxState.COLLECTING, d(id).state)
    }

    @Test fun addingDirectlyToAReadyDraftSendsItBackToCollecting() = runBlocking {
        val id = draft(Color.RED)
        ready(id)
        assertEquals(AddOutcome.REPEAT, inbox.addPhoto(id, jpeg(Color.RED), fromShare = false))
        assertEquals(InboxState.READY, d(id).state)
        assertEquals(AddOutcome.ADDED, inbox.addText(id, "one more line"))
        assertEquals(InboxState.COLLECTING, d(id).state)
    }

    @Test fun anAddedDraftTakesNothingMore() = runBlocking {
        val id = draft(Color.RED)
        ready(id)
        inbox.convert(id, d(id).rev)
        assertEquals(AddOutcome.REFUSED, inbox.addPhoto(id, jpeg(Color.BLUE), fromShare = false))
        assertEquals(AddOutcome.REFUSED, inbox.addText(id, "late"))
        assertTrue(inbox.addToDraft(share(Color.GREEN), id) is InboxResult.Invalid)
    }

    @Test fun readyNeedsAPhoto() = runBlocking {
        val id = draft(text = "only words")
        assertTrue(inbox.markReady(id, null) is InboxResult.Invalid)
    }

    @Test fun labelsMustBeDifferent() = runBlocking {
        val id = draft(Color.RED, Color.BLUE)
        val (a, b) = photosOf(id).map { it.id }
        assertTrue(inbox.saveFields(id, fields(labels = mapOf(a to "Rani", b to "rani")), null, review = true) is InboxResult.Invalid)
        assertEquals("", photosOf(id).first().label)
    }

    @Test fun conversionNeedsEveryRequiredFieldAndGuessesNone() = runBlocking {
        val id = draft(Color.RED)
        inbox.markReady(id, null)
        suspend fun refused(f: InboxFields, message: String) {
            inbox.saveFields(id, f, null, review = true)
            assertEquals(InboxResult.Invalid(message), inbox.convert(id, d(id).rev))
        }
        refused(fields(w = 0), "Choose a wholesaler")
        refused(fields(name = " "), "Enter the saree name")
        refused(fields(price = null), "Enter the wholesale price")
        refused(fields(margin = null), "Enter the selling price")
        assertEquals(0, db.sareeDao().getAll(0).size)
    }

    @Test fun conversionMovesPhotosToOneSareeAndRetriesReturnIt() = runBlocking {
        val id = draft(Color.RED, Color.RED - 1)
        val paths = photosOf(id).map { it.filePath }
        ready(id)
        val rev = d(id).rev
        val results = coroutineScope { List(2) { async { inbox.convert(id, rev) } }.awaitAll() }
        val sareeId = (results[0] as InboxResult.Ok).id
        assertEquals(results[0], results[1])
        assertEquals(results[0], inbox.convert(id, rev))
        assertEquals(1, db.sareeDao().getAll(0).size)
        assertEquals(paths, db.sareePhotoDao().get(sareeId).map { it.filePath })
        assertTrue(photosOf(id).all { it.filePath.isEmpty() && it.hash.isNotEmpty() })
        assertEquals(InboxState.ADDED, d(id).state)
        assertEquals(999, db.sareeDao().get(sareeId)!!.sellingPrice)
        val colors = db.sareeColorDao().get(sareeId)
        assertEquals(paths.toSet(), colors.map { it.photoPath }.toSet())
        assertEquals("every photo has its own color name", 2, colors.map { it.colorName }.distinct().size)

        // Deleting the draft leaves the saree's files; deleting the saree removes them.
        inbox.delete(id)
        assertTrue(paths.all { photos.file(it).isFile })
        sarees.delete(sareeId)
        assertTrue(paths.none { photos.file(it).isFile })
    }

    @Test fun aLabelBecomesThatPhotosColor() = runBlocking {
        val id = draft(Color.RED)
        ready(id, fields(labels = mapOf(photosOf(id).single().id to "Design A")))
        val sareeId = (inbox.convert(id, d(id).rev) as InboxResult.Ok).id
        assertEquals("Design A", db.sareeColorDao().get(sareeId).single().colorName)
    }

    @Test fun aDeletedSareeLeavesTheDraftAddedAndSaysSo() = runBlocking {
        val id = draft(Color.RED)
        ready(id)
        val rev = d(id).rev
        sarees.delete((inbox.convert(id, rev) as InboxResult.Ok).id)
        assertNull(d(id).sareeId)
        assertTrue(inbox.convert(id, rev) is InboxResult.Invalid)
    }

    @Test fun aStaleRevisionIsRefused() = runBlocking {
        val id = draft(Color.RED)
        ready(id)
        val old = d(id).rev
        inbox.saveFields(id, fields(name = "Changed elsewhere"), old, review = true)
        assertEquals(InboxResult.Conflict, inbox.saveFields(id, fields(), old, review = true))
        assertEquals(InboxResult.Conflict, inbox.convert(id, old))
    }

    @Test fun aDuplicateNameOrCodeChangesNothing() = runBlocking {
        val first = draft(Color.RED)
        ready(first, fields(code = "VK1"))
        inbox.convert(first, d(first).rev)
        val second = draft(Color.BLUE)
        val path = photosOf(second).single().filePath
        for (f in listOf(fields(), fields(name = "Another", code = "vk1"))) {
            ready(second, f)
            val rev = d(second).rev
            assertTrue(inbox.convert(second, rev) is InboxResult.Invalid)
            assertEquals("rolled back", path, photosOf(second).single().filePath)
            assertEquals(InboxState.READY, d(second).state)
            assertEquals(rev, d(second).rev)
        }
        assertTrue(inbox.warnings(second).sameCode)
        assertEquals(1, db.sareeDao().getAll(0).size)
        assertTrue(photos.file(path).isFile)
    }

    @Test fun anOrdinarySaveCannotTakeADraftsPhoto() = runBlocking {
        val id = draft(Color.RED)
        val path = photosOf(id).single().filePath
        val result = sarees.save(SareeDraft(wholesalerId = wholesaler, name = "X", code = "", price = 1, margin = 0, status = SareeStatus.AVAILABLE, notes = "", photoPaths = listOf(path), colors = emptyList()))
        assertTrue(result is SaveResult.Invalid)
        sarees.discardUpload(path)
        assertTrue(photos.file(path).isFile)
    }

    @Test fun addSareeNowGetsCopiesAndTheShareStaysUntilSaved() = runBlocking {
        val id = share(Color.RED, text = "hello")
        val staged = inbox.copiesForNewSaree(id)!!
        assertEquals("hello", staged.text)
        assertNotEquals(photosOf(id).single().filePath, staged.photoPaths.single())
        assertTrue(photos.file(staged.photoPaths.single()).isFile)
        assertEquals(InboxState.UNSORTED, d(id).state)
    }

    @Test fun aShareIsSavedWithItsFilesBeforeAnythingIsChosen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = java.io.File(context.cacheDir, "shared.png").apply { writeBytes(jpeg(Color.RED)) }
        val missing = android.net.Uri.fromFile(java.io.File(context.cacheDir, "nothing.png"))
        val id = ShareIntake(context, inbox).save("Georgette", listOf(android.net.Uri.fromFile(file), missing), emptyList())
        file.delete()
        assertEquals(InboxState.UNSORTED, d(id).state)
        assertEquals(1, d(id).missingCount)
        assertTrue(photos.file(photosOf(id).single().filePath).isFile)
    }

    @Test fun deletingADraftRemovesItsFiles() = runBlocking {
        val id = draft(Color.RED)
        val path = photosOf(id).single().filePath
        inbox.delete(id)
        assertFalse(photos.file(path).exists())
    }

    // ----- Add to Catalogue on the phone -----

    private fun video(hash: String): VideoStore.Saved {
        val files = ApplicationProvider.getApplicationContext<Context>().filesDir
        val id = java.util.UUID.randomUUID().toString()
        val saved = VideoStore.Saved("videos/$id.mp4", "video_thumbs/$id.jpg", 1000, 3, hash)
        listOf(saved.path, saved.thumbPath).forEach { java.io.File(files, it).apply { parentFile!!.mkdirs() }.writeText("abc") }
        return saved
    }

    private fun exists(path: String) = java.io.File(ApplicationProvider.getApplicationContext<Context>().filesDir, path).isFile

    @Test fun videosStayWithADraftAndRepeatsAreLeftOut() = runBlocking {
        val id = share(android.graphics.Color.RED)
        val first = video("a")
        assertEquals(AddOutcome.ADDED, inbox.addVideo(id, first))
        assertEquals(InboxResult.Ok(id), inbox.keepAsNewDraft(id))
        ready(id)
        val again = video("a")
        assertEquals(AddOutcome.REPEAT, inbox.addVideo(id, again, fromShare = false))
        assertEquals(false, exists(again.path))
        assertEquals(InboxState.READY, d(id).state)
        assertEquals(AddOutcome.ADDED, inbox.addVideo(id, video("b"), fromShare = false))
        assertEquals(InboxState.COLLECTING, d(id).state)

        val other = share(android.graphics.Color.BLUE)
        inbox.addVideo(other, video("c"))
        assertEquals(InboxResult.Ok(id), inbox.addToDraft(other, id))
        assertEquals(3, db.inboxDao().items(id).count { it.type == InboxItemType.VIDEO })
        assertEquals(true, exists(first.path))
    }

    @Test fun addingToTheCatalogueMovesVideosOnceAndInOrder() = runBlocking {
        val id = draft(android.graphics.Color.RED)
        val a = video("a")
        val b = video("b")
        inbox.addVideo(id, a, fromShare = false)
        inbox.addVideo(id, b, fromShare = false)
        ready(id)
        val result = inbox.convert(id, d(id).rev)
        val sareeId = (result as InboxResult.Ok).id
        assertEquals(listOf(a.path, b.path), db.sareeVideoDao().get(sareeId).map { it.filePath })
        assertEquals(InboxResult.Ok(sareeId), inbox.convert(id, d(id).rev))
        inbox.delete(id)
        assertEquals(true, exists(a.path) && exists(a.thumbPath))
    }

    @Test fun aMissingVideoFileRefusesTheSareeAndChangesNothing() = runBlocking {
        val id = draft(android.graphics.Color.RED)
        val a = video("a")
        inbox.addVideo(id, a, fromShare = false)
        ready(id)
        java.io.File(ApplicationProvider.getApplicationContext<Context>().filesDir, a.path).delete()
        assertEquals(true, inbox.convert(id, d(id).rev) is InboxResult.Invalid)
        assertEquals(0, sareeCount())
        assertEquals(listOf(a.path), db.inboxDao().items(id).filter { it.type == InboxItemType.VIDEO }.map { it.filePath })
    }

    @Test fun aVideoAloneIsNotReady() = runBlocking {
        val id = inbox.startShare(1)
        inbox.addVideo(id, video("a"))
        assertEquals(InboxResult.Ok(id), inbox.keepAsNewDraft(id))
        assertEquals(true, inbox.markReady(id, null) is InboxResult.Invalid)
    }

    private fun sareeCount() = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM saree").use { it.moveToFirst(); it.getInt(0) }

    @Test fun phoneAddSavesTheLatestEditsAndKeepsEverything() = runBlocking {
        val id = draft(Color.RED, Color.BLUE)
        ready(id)
        val (first, second) = photosOf(id)
        val files = listOf(first.filePath, second.filePath)
        val typed = fields(name = "Edited Name", price = 900, margin = 250, code = "PH-1", labels = mapOf(first.id to "Rani", second.id to "Teal"))
        val r = inbox.addFromPhone(id, typed.copy(notes = "Blouse included"), d(id).rev) as InboxResult.Ok
        val saree = db.sareeDao().get(r.id)!!
        assertEquals("Edited Name", saree.name)
        assertEquals("PH-1", saree.code)
        assertEquals("Blouse included", saree.notes)
        assertEquals(900, saree.wholesalePrice)
        assertEquals(250, saree.margin)
        assertEquals(files, db.sareePhotoDao().get(r.id).map { it.filePath })
        assertEquals(listOf("Rani", "Teal"), db.sareeColorDao().get(r.id).map { it.colorName })
        assertEquals(InboxState.ADDED, d(id).state)
    }

    @Test fun phoneAddThatIsRefusedSavesTheEditsAndStaysReady() = runBlocking {
        val id = draft(Color.RED)
        ready(id)
        val refused = listOf(
            fields(name = "") to "Enter the saree name",
            fields(price = null) to "Enter the wholesale price",
            fields(margin = null) to "Enter the selling price",
            fields(w = 0) to "Choose a wholesaler",
        )
        for ((typed, message) in refused) {
            assertEquals(InboxResult.Invalid(message), inbox.addFromPhone(id, typed.copy(notes = message), d(id).rev))
            assertEquals(InboxState.READY, d(id).state)
            assertEquals(message, d(id).notes)
        }
        assertEquals(0, sareeCount())
        assertTrue(photosOf(id).all { photos.file(it.filePath).isFile })
    }

    @Test fun phoneAddRefusesATakenNameOrCode() = runBlocking {
        val one = draft(Color.RED)
        ready(one, fields(name = "Taken", code = "C1"))
        inbox.convert(one, d(one).rev)
        val two = draft(Color.BLUE)
        ready(two, fields(name = "Free", code = "C2"))
        assertTrue(inbox.addFromPhone(two, fields(name = "taken", code = "C2"), d(two).rev) is InboxResult.Invalid)
        assertTrue(inbox.addFromPhone(two, fields(name = "Free", code = "C1"), d(two).rev) is InboxResult.Invalid)
        assertEquals(InboxState.READY, d(two).state)
        assertEquals(1, sareeCount())
        assertTrue("its photo is still its own", photos.file(photosOf(two).single().filePath).isFile)
    }

    @Test fun phoneAddNeverMakesASecondSaree() = runBlocking {
        val id = draft(Color.RED)
        ready(id)
        val rev = d(id).rev
        val results = coroutineScope { listOf(async { inbox.addFromPhone(id, fields(), rev) }, async { inbox.addFromPhone(id, fields(), rev) }).awaitAll() }
        assertEquals(1, sareeCount())
        val saree = results.filterIsInstance<InboxResult.Ok>().first().id
        // Again after it was added, as after the laptop added it first.
        assertEquals(InboxResult.Ok(saree), inbox.addFromPhone(id, fields(name = "Something else"), rev))
        assertEquals(InboxResult.Ok(saree), inbox.convert(id, rev))
        assertEquals(1, sareeCount())
    }

    @Test fun phoneAddNeedsReadyAndTheShownVersion() = runBlocking {
        val id = draft(Color.RED)
        assertEquals(InboxResult.Invalid("Mark the draft Ready first"), inbox.addFromPhone(id, fields(), d(id).rev))
        ready(id)
        val shown = d(id).rev
        inbox.saveFields(id, fields(name = "Changed on the laptop"), null, review = true)
        assertEquals(InboxResult.Conflict, inbox.addFromPhone(id, fields(), shown))
        assertEquals("Changed on the laptop", d(id).name)
        assertEquals(0, sareeCount())
    }
}
