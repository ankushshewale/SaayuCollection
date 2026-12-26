package com.saayu.collection.data

import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** A backup counts only while it reads back as it was checked, and is deleted only with another one just proved. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34], application = android.app.Application::class)
class BackupLibraryTest {
    @get:Rule val temp = TemporaryFolder()

    private class PlainFiles(private val folderPath: String) : BackupFiles {
        var refuseDelete = false
        override fun stat(id: String) = File(id).takeIf { it.isFile }?.let { BackupFiles.Stat(it.length(), it.lastModified()) }
        override fun open(id: String) = File(id).inputStream()
        override fun delete(id: String) = !refuseDelete && File(id).delete()
        override fun inFolder(id: String, folder: String) = File(id).parent == folder
        override fun folderReachable(folder: String) = File(folderPath).isDirectory
        override fun folderName(folder: String) = "Backups"
        override fun create(folder: String, name: String, mime: String) = File(folder, name).path
    }

    private lateinit var folder: File
    private lateinit var phone: File
    private lateinit var database: File
    private lateinit var files: PlainFiles
    private var list = listOf<BackupRecord>()
    private var last = -1L
    private var restoring = false
    private var previousKept = false
    private var clock = 1_000_000_000L

    private val library by lazy {
        BackupLibrary(
            files, { list }, { list = it }, { last = it }, { folder.path }, phone, temp.newFolder("work"),
            restoreBusy = { restoring }, safetyNeeded = { previousKept }, now = { clock }, lock = Mutex(),
        )
    }

    @Before fun setUp() {
        folder = temp.newFolder("backups")
        phone = temp.newFolder("phone")
        files = PlainFiles(folder.path)
        database = File(temp.newFolder("db"), "saayu.db")
        SQLiteDatabase.openOrCreateDatabase(database, null).use { sql ->
            listOf(
                "saree_photo (filePath TEXT)", "saree_color (photoPath TEXT)", "order_item (photoPath TEXT)", "cart_item (photoPath TEXT)",
                "saree_video (filePath TEXT, sizeBytes INTEGER, thumbPath TEXT)", "parcel_photo (filePath TEXT)",
                "inbox_item (filePath TEXT, sizeBytes INTEGER, thumbPath TEXT)",
            ).forEach { sql.execSQL("CREATE TABLE $it") }
            sql.version = BackupManager.DB_VERSION
        }
    }

    private fun media(path: String, text: String) = File(phone, path).apply { parentFile!!.mkdirs(); writeText(text) }

    /** A backup of what is on the phone now, listed as checked unless said otherwise. */
    private fun backup(name: String, withVideos: Boolean = true, checked: Boolean = true, safety: Boolean = false, dir: File = folder, password: String? = null): String {
        clock += 1000
        val file = File(dir, name)
        file.outputStream().use { out ->
            fun write(to: java.io.OutputStream) = BackupZip.write(
                to, database, File(phone, "photos"), videosDir = if (withVideos) File(phone, "videos") else null,
            )
            if (password == null) write(out) else BackupCrypto.protect(out, password).use { write(it) }
        }
        library.add(BackupRecord(clock, name, file.path, file.length(), 0, 0, 0, 0, 0, 0, safety = safety, protected = password != null))
        if (checked) runBlocking { assertNull(library.check(file.path, password)) }
        return file.path
    }

    private fun record(path: String) = list.single { it.uri == path }
    private fun plan(path: String, other: String? = null, own: String? = null) = runBlocking { library.plan(path, other, own) }
    private fun refused(path: String) = (plan(path) as DeletePlan.Refused).reason

    @Test fun onlyACheckedUnchangedFileCountsAsTheLastBackup() = runBlocking {
        media("photos/a.jpg", "one")
        val old = backup("old.zip")
        val unchecked = backup("new.zip", checked = false)
        assertEquals("Not checked", record(unchecked).status())
        assertEquals(record(old).time, last)
        backup("safety.zip", safety = true)
        assertEquals(record(old).time, last)
        assertNull(library.check(unchecked, null))
        assertEquals(record(unchecked).time, last)
    }

    @Test fun sameSizeChangedBytesTruncatedAndMissingFilesDoNotCount() = runBlocking {
        media("photos/a.jpg", "one")
        val path = backup("a.zip")
        val file = File(path)
        val bytes = file.readBytes()
        val stamp = file.lastModified()

        val changed = bytes.copyOf().also { it[60] = (it[60] + 1).toByte() }
        file.writeBytes(changed)
        file.setLastModified(stamp + 5000)
        library.refresh()
        assertEquals("Changed since checked", record(path).status())
        assertEquals(0L, last)

        file.writeBytes(bytes.copyOf(bytes.size / 2))
        library.refresh()
        assertEquals(0L, last)

        file.delete()
        library.refresh()
        assertEquals("Not found", record(path).status())
        assertNotNull(library.check(path, null))

        file.writeBytes(bytes)
        assertNull(library.check(path, null))
        assertEquals(record(path).time, last)
        // A touched file with the same bytes is read again and still counts.
        file.setLastModified(stamp + 9000)
        library.refresh()
        assertEquals("Verified", record(path).status())
    }

    @Test fun aDamagedFileAndOneLackingNamedMediaFailTheCheck() = runBlocking {
        media("photos/a.jpg", "one")
        val cut = backup("cut.zip", checked = false)
        File(cut).writeBytes(File(cut).readBytes().let { it.copyOf(it.size - 200) })
        assertNotNull(library.check(cut, null))
        assertEquals("Failed check", record(cut).status())

        SQLiteDatabase.openDatabase(database.path, null, SQLiteDatabase.OPEN_READWRITE).use { it.execSQL("INSERT INTO order_item VALUES ('photos/gone.jpg')") }
        val short = backup("short.zip", checked = false)
        assertTrue(library.check(short, null)!!.contains("not in the file"))
        assertEquals(0L, last)
    }

    @Test fun deletingNeedsAnotherCheckedCopyReadJustNow() {
        media("photos/a.jpg", "one")
        val first = backup("first.zip")
        assertTrue(refused(first).contains("only verified copy"))
        backup("safety.zip", safety = true)
        assertTrue("a safety copy does not count", refused(first).contains("only verified copy"))
        val second = backup("second.zip")
        assertEquals(DeletePlan.Ready(0, 0, "second.zip"), plan(first))
        // Changed between listing and deleting: caught by the fresh read.
        File(second).writeText("not a backup")
        assertTrue(refused(first).contains("only verified copy"))
        assertTrue(File(first).exists())
    }

    @Test fun nothingIsDeletedWhileARestoreNeedsItOrOutsideTheFolder() {
        media("photos/a.jpg", "one")
        val first = backup("first.zip")
        val safety = backup("safety.zip", safety = true)
        backup("second.zip")
        restoring = true
        assertTrue(refused(first).contains("restore"))
        restoring = false
        previousKept = true
        assertTrue(refused(safety).contains("safety copy"))
        val outside = backup("away.zip", dir = temp.newFolder("elsewhere"))
        assertTrue(refused(outside).contains("outside the backup folder"))
        library.removeFromList(outside)
        assertTrue(File(outside).exists())
    }

    @Test fun mediaFoundNowhereElseBlocksAndMediaOnlyOnThePhoneWarns() = runBlocking {
        media("photos/a.jpg", "one")
        val video = media("videos/v.mp4", "a video")
        val full = backup("full.zip")
        backup("photos-only.zip", withVideos = false)

        assertEquals(DeletePlan.Ready(1, 0, "photos-only.zip"), plan(full))
        video.delete()
        assertTrue(refused(full).contains("only in this file"))
        assertTrue(File(full).exists())

        video.writeText("a video")
        assertNotNull("an unticked warning does not delete", library.delete(full, DeletePlan.Ready(0, 0, "")))
        files.refuseDelete = true
        assertNotNull(library.delete(full, DeletePlan.Ready(1, 0, "")))
        assertEquals(1, list.count { it.uri == full })
        files.refuseDelete = false
        assertNull(library.delete(full, DeletePlan.Ready(1, 0, "")))
        assertTrue(!File(full).exists() && list.none { it.uri == full })
    }

    @Test fun aProtectedOtherCopyNeedsItsPassword() {
        media("photos/a.jpg", "one")
        backup("locked.zip", password = "right words")
        val plain = backup("plain.zip")
        assertEquals(DeletePlan.NeedsPassword("locked.zip", forOther = true, wrong = false), plan(plain))
        assertEquals(DeletePlan.NeedsPassword("locked.zip", forOther = true, wrong = true), plan(plain, other = "wrong words"))
        assertEquals(DeletePlan.Ready(0, 0, "locked.zip"), plan(plain, other = "right words"))
    }
}
