package com.saayu.collection.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

/** A backup behind a password: it opens with the right one only, and any damage is noticed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ProtectedBackupTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var db: AppDatabase? = null

    @After fun close() { db?.close() }

    private fun protect(plain: ByteArray, password: String) = ByteArrayOutputStream().also { out ->
        BackupCrypto.protect(out, password, iterations = 1000).use { it.write(plain) }
    }.toByteArray()

    private fun openAll(file: ByteArray, password: String) = BackupCrypto.open(ByteArrayInputStream(file), password).use { it.readBytes() }

    /** More than two blocks, so there are whole blocks to lose at the end. */
    private val plain = ByteArray((2 shl 20) + 500) { (it % 251).toByte() }

    @Test fun onlyTheRightPasswordOpensItAndNothingReadsInTheFile() {
        val file = protect(plain, "correct horse")
        assertArrayEquals(plain, openAll(file, "correct horse"))
        assertTrue(BackupCrypto.isProtected(ByteArrayInputStream(file).buffered()))
        assertFalse(BackupCrypto.isProtected(ByteArrayInputStream(plain).buffered()))
        assertThrows(java.io.IOException::class.java) { openAll(file, "correct horsf") }
    }

    @Test fun aChangedOrShortenedFileIsRefused() {
        val file = protect(plain, "correct horse")
        for (at in listOf(12, 30, 2000, file.size - 1)) {
            val bad = file.copyOf().also { it[at] = (it[at] + 1).toByte() }
            assertThrows("byte $at", Exception::class.java) { openAll(bad, "correct horse") }
        }
        for (length in listOf(file.size - 1, file.size - 600, (1 shl 20) + 45, 45)) {
            assertThrows("cut to $length", Exception::class.java) { openAll(file.copyOf(length), "correct horse") }
        }
    }

    @Test fun restoreAsksForThePasswordAndChangesNothingUntilItIsRight() = runBlocking {
        val database = Room.databaseBuilder(context, AppDatabase::class.java, BackupManager.DB_NAME).allowMainThreadQueries().build().also { db = it }
        database.wholesalerDao().insert(Wholesaler(name = "Demo"))
        database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        val backup = File(context.cacheDir, "protected.saayu")
        backup.outputStream().use { out ->
            BackupCrypto.protect(out, "correct horse", iterations = 1000).use {
                BackupZip.write(it, context.getDatabasePath(BackupManager.DB_NAME), File(context.filesDir, "photos"))
            }
        }
        val manager = RestoreManager(context, database)
        val laptop = manager.inspect(fromLaptop = true) { backup.inputStream() }
        assertTrue(laptop.toString(), laptop is RestoreState.Failed)
        assertEquals(RestoreState.Password(null), manager.inspect(fromLaptop = false) { backup.inputStream() })
        val wrong = manager.unlock("something else")
        assertNotNull((wrong as RestoreState.Password).error)
        val right = manager.unlock("correct horse")
        assertTrue(right.toString(), right is RestoreState.Preview && right.preview.protected)
        assertEquals("Demo", database.wholesalerDao().getAll().single().name)
    }
}
