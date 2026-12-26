package com.saayu.collection

import com.saayu.collection.data.BackupZip
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Robolectric: the list at the end of a backup is written with Android's JSON classes. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34], application = android.app.Application::class)
class BackupZipTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun roundTripKeepsDatabaseAndPhotos() {
        val db = tmp.newFile("saayu.db").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val photos = tmp.newFolder("photos")
        File(photos, "a.jpg").writeBytes(byteArrayOf(9, 9))
        File(photos, "b.jpg").writeBytes(byteArrayOf(8))
        val out = ByteArrayOutputStream()
        BackupZip.write(out, db, photos)

        val target = tmp.newFolder("restored")
        BackupZip.extract(ByteArrayInputStream(out.toByteArray()), target)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), File(target, "saayu.db").readBytes())
        assertArrayEquals(byteArrayOf(9, 9), File(target, "photos/a.jpg").readBytes())
        assertArrayEquals(byteArrayOf(8), File(target, "photos/b.jpg").readBytes())
        assertEquals(2, File(target, "photos").listFiles()!!.size)
    }

    @Test fun backupWithoutPhotosFolderStillWorks() {
        val db = tmp.newFile("saayu.db").apply { writeBytes(byteArrayOf(5)) }
        val out = ByteArrayOutputStream()
        BackupZip.write(out, db, File(tmp.root, "missing"))
        val target = tmp.newFolder("restored")
        BackupZip.extract(ByteArrayInputStream(out.toByteArray()), target)
        assertTrue(File(target, "saayu.db").exists())
    }

    @Test fun entriesOutsideTheTargetAreRefused() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use {
            it.putNextEntry(ZipEntry("../evil.txt"))
            it.write(1)
            it.closeEntry()
        }
        val target = tmp.newFolder("restored")
        try {
            BackupZip.extract(ByteArrayInputStream(out.toByteArray()), target)
            fail("expected the unsafe entry to be refused")
        } catch (e: IllegalArgumentException) {
            assertFalse(File(tmp.root, "evil.txt").exists())
        }
    }
}
