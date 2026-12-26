package com.saayu.collection.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.zip.ZipFile

/** Disposable data only: every file and row here is made by the test. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MediaCleanerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: AppDatabase
    private val now = System.currentTimeMillis()
    private var saving = false
    private val root get() = context.filesDir

    private fun openDb() = Room.databaseBuilder(context, AppDatabase::class.java, BackupManager.DB_NAME).allowMainThreadQueries().build()
    private fun cleaner() = MediaCleaner(context, db, { saving }, { now })

    @Before fun setUp() {
        context.getDatabasePath(BackupManager.DB_NAME).delete()
        listOf("photos", "parcels", "videos", "video_thumbs", MediaCleaner.TRASH).forEach { File(root, it).deleteRecursively() }
        File(root, MediaCleaner.RESTORE_MARKER).delete()
        db = openDb()
    }

    @After fun tearDown() { runCatching { db.close() } }

    private fun file(path: String, text: String = path, ageDays: Int = 30): String {
        val f = File(root, path).apply { parentFile!!.mkdirs(); writeText(text) }
        f.setLastModified(now - ageDays * 24L * 60 * 60 * 1000)
        return path
    }

    private fun photo(ageDays: Int = 30) = file("photos/${UUID.randomUUID()}.jpg", ageDays = ageDays)
    private fun label(ageDays: Int = 30) = file("parcels/${UUID.randomUUID()}.png", ageDays = ageDays)

    private class Data(val used: List<String>, val soldOutPhoto: String, val sareeId: Long)

    /** A sold-out saree on an archived cancelled order, a draft and both kinds of parcel, all with files. */
    private suspend fun referenced(): Data {
        val w = db.wholesalerDao().insert(Wholesaler(name = "Demo"))
        val saree = db.sareeDao().insert(Saree(wholesalerId = w, name = "Sold", wholesalePrice = 100, margin = 10, status = SareeStatus.SOLD_OUT, createdAt = 1))
        val sold = photo(400)
        db.sareePhotoDao().insert(SareePhoto(sareeId = saree, filePath = sold))
        val color = photo()
        db.sareeColorDao().insert(SareeColor(sareeId = saree, colorName = "Red", photoPath = color))
        val customer = db.customerDao().insert(Customer(name = "Demo Customer"))
        val order = db.orderDao().insert(
            SareeOrder(customerId = customer, sareeId = saree, sellingPrice = 110, wholesalePrice = 100, status = OrderStatus.CANCELLED, archivedAt = 5),
        )
        val draft = db.inboxDao().insert(InboxDraft(state = InboxState.COLLECTING))
        val draftPhoto = photo()
        db.inboxDao().insert(InboxItem(draftId = draft, type = InboxItemType.PHOTO, filePath = draftPhoto))
        val pending = db.shippingDao().insert(Parcel())
        val pendingLabel = label()
        db.shippingDao().insert(ParcelPhoto(parcelId = pending, filePath = pendingLabel))
        val attached = db.shippingDao().insert(Parcel(state = ParcelState.ATTACHED))
        val attachedLabel = label()
        db.shippingDao().insert(ParcelPhoto(parcelId = attached, filePath = attachedLabel))
        db.shippingDao().insert(ParcelOrder(order, attached))
        val uploaded = photo()
        WebUploads(context).add(uploaded)
        val inText = photo()
        db.appTextDao().put(AppText("note", "see $inText"))
        return Data(listOf(sold, color, draftPhoto, pendingLabel, attachedLabel, uploaded, inText), sold, saree)
    }

    private fun unused(): List<String> = runBlocking { (cleaner().scan() as MediaCleaner.Scan.Ok).unused.map { it.path }.sorted() }
    private fun blocked(): String = runBlocking { (cleaner().scan() as MediaCleaner.Scan.Blocked).message }
    private fun exists(path: String) = File(root, path).isFile
    private fun trashed(path: String) = exists("${MediaCleaner.TRASH}/$path")

    @Test fun onlyOldUnusedPhotosAndLabelsAreOffered() = runBlocking {
        val data = referenced()
        val orphan = photo()
        val oldLabel = label()
        val fresh = photo(ageDays = 1)
        val others = listOf(
            file("videos/${UUID.randomUUID()}.mp4"), file("video_thumbs/${UUID.randomUUID()}.jpg"),
            file("parcels/share-3-abc"), file("photos/holiday.jpg"), file("photos/deeper/${UUID.randomUUID()}.jpg"),
        )
        val outside = file("elsewhere/${UUID.randomUUID()}.jpg")
        val link = File(root, "photos/${UUID.randomUUID()}.jpg")
        Files.createSymbolicLink(link.toPath(), File(root, outside).toPath())

        val scan = cleaner().scan() as MediaCleaner.Scan.Ok
        assertEquals(listOf(orphan, oldLabel).sorted(), scan.unused.map { it.path }.sorted())
        assertEquals(1, scan.recent)

        // Even asked for by name, nothing but the two unused files moves.
        val everything = (data.used + others + outside + fresh + orphan + oldLabel).toSet()
        val r = cleaner().moveToTrash(everything)
        assertEquals(2, r.done)
        assertEquals(everything.size - 2, r.skipped)
        (data.used + others + fresh + outside).forEach { assertTrue(it, exists(it)) }
        assertTrue(trashed(orphan) && trashed(oldLabel))
    }

    @Test fun trashCanBeRestoredAndIsOnlyEmptiedWhenAsked() = runBlocking {
        referenced()
        val a = photo()
        val b = photo()
        val c = cleaner()
        c.moveToTrash(setOf(a, b))
        assertEquals(2, c.trashed().size)
        assertEquals((a.length + b.length).toLong(), c.trashBytes())
        // Scanning and reopening never remove anything from Trash.
        c.scan()
        assertTrue(trashed(a) && trashed(b))

        assertEquals(1, c.restore(setOf(a)).done)
        assertTrue(exists(a) && !trashed(a))

        val r = c.emptyTrash(setOf(b))
        assertEquals(1, r.done)
        assertEquals(b.length.toLong(), r.bytes)
        assertFalse(exists(b) || trashed(b))
        assertTrue(exists(a))
    }

    @Test fun restoreNeverOverwritesADifferentFile() = runBlocking {
        referenced()
        val same = photo()
        val other = photo()
        val c = cleaner()
        c.moveToTrash(setOf(same, other))
        file(same)                      // an older backup brought the same photo back
        file(other, "something else")   // a different file now has the name
        val r = c.restore(setOf(same, other))
        assertEquals(1, r.done)
        assertEquals(1, r.skipped)
        assertFalse(trashed(same))
        assertTrue(trashed(other))
        assertEquals("something else", File(root, other).readText())
    }

    @Test fun aFileUsedAgainIsNeverMovedOrDeleted() = runBlocking {
        val data = referenced()
        val later = photo()
        val inTrash = photo()
        val c = cleaner()
        assertEquals(listOf(inTrash, later).sorted(), unused())
        c.moveToTrash(setOf(inTrash))
        // Both get used after the list was shown.
        db.sareePhotoDao().insert(SareePhoto(sareeId = data.sareeId, filePath = later))
        db.sareePhotoDao().insert(SareePhoto(sareeId = data.sareeId, filePath = inTrash))
        assertEquals(0, c.moveToTrash(setOf(later)).done)
        assertTrue(exists(later))
        assertTrue(c.trashed().single().inUse)
        assertEquals(0, c.emptyTrash(setOf(inTrash)).done)
        assertTrue(exists(inTrash))
    }

    @Test fun nothingIsOfferedWhenTheAnswerCannotBeTrusted() = runBlocking {
        val orphan = photo()
        // No row has a photo: everything would look unused.
        assertTrue(blocked().contains("not safe"))
        val data = referenced()
        assertEquals(listOf(orphan), unused())

        db.sareePhotoDao().insert(SareePhoto(sareeId = data.sareeId, filePath = "/sdcard/DCIM/a.jpg"))
        assertTrue(blocked().contains("does not understand"))
        assertEquals(0, cleaner().moveToTrash(setOf(orphan)).done)
        assertTrue(exists(orphan))
    }

    @Test fun missingPhotosRestoreSavingAndBusyAllBlock() = runBlocking {
        val data = referenced()
        val orphan = photo()

        saving = true
        assertTrue(blocked().contains("still being saved"))
        saving = false

        File(root, MediaCleaner.RESTORE_MARKER).createNewFile()
        assertTrue(blocked().contains("restore did not finish"))
        assertEquals(0, cleaner().moveToTrash(setOf(orphan)).done)
        File(root, MediaCleaner.RESTORE_MARKER).delete()

        MediaCleaner.lock.lock()
        try {
            assertTrue(blocked().contains("backup or restore"))
        } finally {
            MediaCleaner.lock.unlock()
        }

        // Every stored photo gone, as after a half-done copy.
        data.used.forEach { File(root, it).delete() }
        assertTrue(blocked().contains("can be found"))
        assertTrue(exists(orphan))
    }

    @Test fun aDatabaseErrorChangesNothing() = runBlocking {
        referenced()
        val orphan = photo()
        db.openHelper.writableDatabase.execSQL("DROP TABLE saree_color")
        assertTrue(cleaner().scan() is MediaCleaner.Scan.Blocked)
        assertTrue(cleaner().moveToTrash(setOf(orphan)).message != null)
        assertTrue(exists(orphan))
    }

    @Test fun backupLeavesTrashOutAndRestoreKeepsItAndBringsPhotosBack() = runBlocking {
        referenced()
        val orphan = photo()
        val gone = photo()
        val manager = BackupManager(context, db, SettingsStore(context))
        val before = File(context.cacheDir, "before.zip")
        assertNull(manager.backupToFile(before))
        val c = cleaner()
        c.moveToTrash(setOf(orphan, gone))

        val after = File(context.cacheDir, "after.zip")
        assertNull(manager.backupToFile(after))
        ZipFile(after).use { zip -> assertTrue(zip.entries().asSequence().none { it.name.contains(MediaCleaner.TRASH) || it.name == orphan }) }

        // The older backup still has both photos; restoring it leaves Trash as it was.
        restoreNow(context, db) { before.inputStream() }
        db = openDb()
        assertFalse(File(root, MediaCleaner.RESTORE_MARKER).exists())
        assertTrue(exists(orphan) && trashed(orphan) && trashed(gone))
        assertEquals(1, cleaner().restore(setOf(orphan)).done)
        assertFalse(trashed(orphan))
        assertArrayEquals(orphan.toByteArray(), File(root, orphan).readBytes())
    }
}
