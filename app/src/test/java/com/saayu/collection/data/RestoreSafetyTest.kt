package com.saayu.collection.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** The restore must end with the previous data or the backup's data, never a mix, and never lose either copy. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class RestoreSafetyTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var db: AppDatabase? = null
    private val prefs get() = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    @After fun close() { db?.close() }

    /** A crash: nothing in the app catches it, as when the process dies. */
    private class Killed : Error()

    private fun open(): AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, BackupManager.DB_NAME)
        .allowMainThreadQueries().build().also { db = it }

    private fun file(path: String) = File(context.filesDir, path)
    private fun put(path: String, text: String) = file(path).apply { parentFile!!.mkdirs(); writeText(text) }

    private suspend fun names(): List<String> = open().let { d -> d.sareeDao().getAll(0).map { it.name }.sorted().also { d.close() } }
    private fun media(): Map<String, String> = BackupZip.MEDIA_DIRS.flatMap { dir ->
        File(context.filesDir, dir).listFiles().orEmpty().map { "$dir/${it.name}" to it.readText() }
    }.toMap()

    private suspend fun addSaree(d: AppDatabase, id: Long, name: String, photo: String) {
        d.sareeDao().insert(Saree(id = id, wholesalerId = 1, name = name, code = "C$id", wholesalePrice = 500, margin = 100, createdAt = id))
        d.sareePhotoDao().insert(SareePhoto(sareeId = id, filePath = photo, sortOrder = 0))
    }

    private fun zipOfNow(d: AppDatabase, videos: Boolean = true): File {
        d.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        val out = File(context.cacheDir, "old-${System.nanoTime()}.zip")
        out.outputStream().use {
            BackupZip.write(
                it, context.getDatabasePath(BackupManager.DB_NAME), file("photos"), file("video_thumbs"), if (videos) file("videos") else null, file("parcels"),
                BackupSettings.export(prefs),
            )
        }
        return out
    }

    private lateinit var backup: File

    /** A backup holding "Old", then the phone moves on to "Old" and "New". */
    @Before fun data() = runBlocking {
        val d = open()
        d.wholesalerDao().insert(Wholesaler(id = 1, name = "Demo"))
        put("photos/old.jpg", "old photo")
        addSaree(d, 1, "Old", "photos/old.jpg")
        prefs.edit().putString("owner_mobile", "111").commit()
        backup = zipOfNow(d)
        put("photos/new.jpg", "new photo")
        addSaree(d, 2, "New", "photos/new.jpg")
        put("photos/unused.jpg", "nothing names me")
        prefs.edit().putString("owner_mobile", "222").commit()
        d.close()
    }

    private val safety get() = File(context.cacheDir, "safety.zip")

    private suspend fun prepare(manager: RestoreManager, from: File = backup) {
        assertTrue(manager.inspect(false) { from.inputStream() } is RestoreState.Preview)
        safety.delete()
        val ready = manager.safety(FileTarget(safety))
        assertTrue(ready.toString(), ready is RestoreState.SafetyReady)
        val done = manager.commit(restoreSettings = true)
        assertTrue(done.toString(), done is RestoreState.Restarting)
        db?.close()
    }

    private suspend fun assertPrevious() {
        assertEquals(listOf("New", "Old"), names())
        assertEquals(setOf("photos/old.jpg", "photos/new.jpg", "photos/unused.jpg"), media().keys)
        assertEquals("new photo", media()["photos/new.jpg"])
        assertEquals("222", prefs.getString("owner_mobile", null))
    }

    @Test fun restoresOnlyAfterAVerifiedSafetyBackupAndKeepsUnusedFiles() = runBlocking {
        val manager = RestoreManager(context, open())
        assertTrue(manager.inspect(false) { backup.inputStream() } is RestoreState.Preview)
        val preview = (manager.state.value as RestoreState.Preview).preview
        assertEquals(1, preview.sareesOnlyHere)
        // Without the safety backup there is nothing to confirm.
        assertTrue(manager.commit(true) is RestoreState.Preview)
        prepare(manager)
        assertEquals(RestoreStartup.Outcome.RESTORED, RestoreStartup.run(context))
        assertEquals(listOf("Old"), names())
        assertEquals("111", prefs.getString("owner_mobile", null))
        // The unused file stays on the phone; the replaced one is in the safety backup.
        assertEquals(setOf("photos/old.jpg", "photos/unused.jpg"), media().keys)
        assertTrue(File(context.filesDir, "restore_work/previous").isDirectory)
        RestoreStartup.finish(context)
        assertFalse(File(context.filesDir, "restore_work").exists())
        // The safety backup itself brings back exactly what was there before.
        restoreNow(context, open()) { safety.inputStream() }
        assertPrevious()
    }

    @Test fun killedAtEveryStepTheNextStartGivesThePreviousDataOrTheNew() = runBlocking {
        val steps = mutableListOf<String>()
        prepare(RestoreManager(context, open()))
        RestoreStartup.run(context) { steps += it }
        assertTrue(steps.size > 10)
        for (at in steps) {
            reset()
            prepare(RestoreManager(context, open()))
            try {
                RestoreStartup.run(context) { if (it == at) throw Killed() }
                throw AssertionError("not stopped at $at")
            } catch (e: Killed) {
            }
            assertEquals(at, RestoreStartup.Outcome.PUT_BACK, RestoreStartup.run(context))
            assertPrevious()
            assertFalse(File(context.filesDir, "restore_work").exists())
        }
    }

    @Test fun aFullPhoneAtAnyStepPutsThePreviousDataBack() = runBlocking {
        for (at in listOf("journal", "aside:saayu.db", "in:saayu.db", "in:photos", "settings", "verified")) {
            reset()
            prepare(RestoreManager(context, open()))
            assertEquals(at, RestoreStartup.Outcome.PUT_BACK, RestoreStartup.run(context) { if (it == at) throw IOException("No space left") })
            assertPrevious()
        }
    }

    @Test fun whenPuttingBackFailsNothingIsDeletedAndTheNextTrySucceeds() = runBlocking {
        prepare(RestoreManager(context, open()))
        val outcome = RestoreStartup.run(context) { if (it == "in:photos" || it.startsWith("back:")) throw IOException("broken") }
        assertEquals(RestoreStartup.Outcome.BROKEN, outcome)
        assertTrue(File(context.filesDir, "restore_work/previous/photos/new.jpg").exists())
        assertTrue(File(context.filesDir, MediaCleaner.RESTORE_MARKER).exists())
        assertEquals(RestoreStartup.Outcome.PUT_BACK, RestoreStartup.run(context))
        assertPrevious()
    }

    @Test fun aSafetyBackupThatCannotBeMadeOrCheckedStopsBeforeAnythingChanges() = runBlocking {
        val manager = RestoreManager(context, open())
        manager.inspect(false) { backup.inputStream() }
        fun refused(target: SafetyTarget) = runBlocking {
            val state = manager.safety(target)
            assertTrue(state.toString(), state is RestoreState.Preview && state.error != null)
            assertTrue(manager.commit(true) is RestoreState.Preview)
        }
        refused(FileTarget(File(context.cacheDir, "cloud.zip"), isLocal = false))
        assertFalse(File(context.cacheDir, "cloud.zip").exists())
        // A file with something in it (the backup being restored) is never written over.
        val before = Digest.of(backup)
        refused(FileTarget(backup))
        assertEquals(before, Digest.of(backup))
        // Storage full while writing.
        refused(object : SafetyTarget by FileTarget(File(context.cacheDir, "full.zip")) {
            override fun write(): OutputStream = object : OutputStream() {
                var n = 0
                override fun write(b: Int) { if (++n > 200) throw IOException("No space left") }
            }
        })
        // Written "successfully" but reads back different.
        val altered = File(context.cacheDir, "altered.zip")
        refused(object : SafetyTarget by FileTarget(altered) {
            override fun read() = ByteArrayInputStream(altered.readBytes().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() })
        })
        db!!.close()
        assertEquals(RestoreStartup.Outcome.NOTHING, RestoreStartup.run(context))
        assertPrevious()
    }

    @Test fun aChangeAfterTheSafetyBackupStopsTheRestore() = runBlocking {
        val manager = RestoreManager(context, open())
        manager.inspect(false) { backup.inputStream() }
        safety.delete()
        manager.safety(FileTarget(safety))
        put("photos/later.jpg", "added meanwhile")
        assertTrue(manager.commit(true) is RestoreState.Failed)
        // Also when the change comes after the confirmation, before the restart.
        file("photos/later.jpg").delete()
        prepare(RestoreManager(context, open()))
        put("photos/later.jpg", "added meanwhile")
        assertEquals(RestoreStartup.Outcome.PUT_BACK, RestoreStartup.run(context))
        assertEquals(listOf("New", "Old"), names())
        assertTrue(file("photos/later.jpg").exists())
    }

    @Test fun thePreviousCopyIsKeptWhenTheSafetyBackupCannotBeReadAgain() = runBlocking {
        prepare(RestoreManager(context, open()))
        assertEquals(RestoreStartup.Outcome.RESTORED, RestoreStartup.run(context))
        safety.delete()
        RestoreStartup.finish(context)
        val kept = File(context.filesDir, RestoreStartup.KEPT).listFiles()!!.single()
        assertTrue(File(kept, "photos/new.jpg").exists())
        assertEquals(RestoreReport.Kind.PREVIOUS_KEPT, RestoreStartup.report(context)!!.kind)
    }

    @Test fun filesAlreadyMissingAreListedAndMustBeConfirmed() = runBlocking {
        file("photos/new.jpg").delete()
        val manager = RestoreManager(context, open())
        manager.inspect(false) { backup.inputStream() }
        val missing = (manager.state.value as RestoreState.Preview).preview.missingNow
        assertEquals(listOf("photos/new.jpg"), missing.map { it.path })
        assertEquals("New, photo", missing.single().label)
        safety.delete()
        assertTrue(manager.safety(FileTarget(safety)) is RestoreState.Preview)
        manager.confirmMissing(true)
        assertTrue(manager.safety(FileTarget(safety)) is RestoreState.SafetyReady)
        assertEquals(listOf("photos/new.jpg"), safety.inputStream().use { BackupZip.read(it, null) }.manifest!!.missing)
    }

    @Test fun aBackupWithoutVideosKeepsOnlyTheVideosTheRestoredDataNames() = runBlocking {
        var d = open()
        put("videos/v1.mp4", "video one")
        d.sareeVideoDao().insert(SareeVideo(sareeId = 1, filePath = "videos/v1.mp4", sizeBytes = 9))
        d.sareeVideoDao().insert(SareeVideo(sareeId = 1, filePath = "videos/gone.mp4", sizeBytes = 3))
        val old = zipOfNow(d, videos = false)
        put("videos/unrelated.mp4", "another")
        d.sareeVideoDao().insert(SareeVideo(sareeId = 2, filePath = "videos/unrelated.mp4", sizeBytes = 7))
        val manager = RestoreManager(context, d)
        manager.inspect(false) { old.inputStream() }
        val preview = (manager.state.value as RestoreState.Preview).preview
        assertEquals(1, preview.videosMatched)
        assertEquals(1, preview.videosMissing)
        manager.confirmMissing(true)
        safety.delete()
        manager.safety(FileTarget(safety))
        assertTrue(manager.commit(true) is RestoreState.Restarting)
        d.close()
        assertEquals(RestoreStartup.Outcome.RESTORED, RestoreStartup.run(context))
        assertEquals("video one", media()["videos/v1.mp4"])
        // The unrelated video belonged only to data that was replaced: it is in the safety backup, not linked here.
        d = open()
        assertEquals(listOf("videos/gone.mp4", "videos/v1.mp4"), d.sareeVideoDao().getAll().map { it.filePath }.sorted())
        assertTrue("videos/unrelated.mp4" in safety.inputStream().use { BackupZip.read(it, null) }.files)
    }

    @Test fun unsafeOrBrokenBackupsAreRefused() = runBlocking {
        fun zip(vararg names: String) = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z -> names.forEach { z.putNextEntry(ZipEntry(it)); z.write(1); z.closeEntry() } }
        }.toByteArray()
        // The same backup with its last part cut off: the list at its end is gone.
        val cut = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                ZipInputStream(backup.inputStream()).use { i ->
                    while (true) {
                        val e = i.nextEntry ?: break
                        if (e.name == BackupZip.MANIFEST_ENTRY) continue
                        z.putNextEntry(ZipEntry(e.name)); i.copyTo(z); z.closeEntry()
                    }
                }
            }
        }.toByteArray()
        val manager = RestoreManager(context, open())
        for (bad in listOf(zip("saayu.db", "../evil"), zip("/abs"), zip("photos/a/b.jpg"), zip("other.txt"), zip("saayu.db"), cut, "not a zip".toByteArray())) {
            assertTrue(manager.inspect(false) { ByteArrayInputStream(bad) } is RestoreState.Failed)
        }
        // Not enough room to unpack.
        val small = RestoreManager(context, db!!, freeBytes = { 50L * 1024 * 1024 + 10 })
        assertTrue(small.inspect(false) { backup.inputStream() } is RestoreState.Failed)
        db!!.close()
        assertPrevious()
    }

    /** Back to the state [data] made, for the next round of a loop. */
    private fun reset() {
        db?.close()
        context.getDatabasePath(BackupManager.DB_NAME).parentFile!!.listFiles()?.forEach { it.delete() }
        (BackupZip.MEDIA_DIRS + listOf("restore_work", MediaCleaner.RESTORE_MARKER)).forEach { file(it).deleteRecursively() }
        data()
    }
}
