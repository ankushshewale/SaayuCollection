package com.saayu.collection.web

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.data.AppDatabase
import com.saayu.collection.data.BackupManager
import com.saayu.collection.data.FileTarget
import com.saayu.collection.data.RestoreManager
import com.saayu.collection.data.RestoreStartup
import com.saayu.collection.data.PhotoStore
import com.saayu.collection.data.SettingsService
import com.saayu.collection.data.SettingsStore
import com.saayu.collection.data.VideoStore
import com.saayu.collection.data.Wholesaler
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SettingsApiTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: AppDatabase
    private lateinit var app: WebApp
    private lateinit var work: File
    private var restored = 0
    private var asked = 0
    private lateinit var restore: RestoreManager

    private fun openDb() = Room.databaseBuilder(context, AppDatabase::class.java, BackupManager.DB_NAME).allowMainThreadQueries().build()

    @Before fun setUp() {
        context.getDatabasePath(BackupManager.DB_NAME).delete()
        db = openDb()
        val settings = SettingsStore(context)
        val photos = PhotoStore(context)
        val videos = VideoStore(context)
        work = File(context.cacheDir, "work").apply { deleteRecursively(); mkdirs() }
        val service = SettingsService(db, settings, photos, videos)
        restore = RestoreManager(context, db)
        asked = 0
        app = WebApp({ null }, handlers = listOf(SettingsApi(service, BackupManager(context, db, settings), work, restore, { asked++ }) { restored++ }))
    }

    @After fun tearDown() { runCatching { db.close() } }

    private fun call(method: String, path: String, body: ByteArray = ByteArray(0), query: Map<String, String> = emptyMap()): HttpResponse = runBlocking {
        val headers = mutableMapOf("host" to "192.168.1.5:8080")
        if (method != "GET") headers["x-saayu-web"] = "1"
        app.signedIn(HttpRequest(method, path, query, headers, body, "192.168.1.8"))
    }

    private fun send(method: String, path: String, json: String = "") = call(method, path, json.toByteArray())
    private fun obj(r: HttpResponse) = JSONObject(String(r.body))

    @Test fun textsAndOptionsAreSaved() {
        assertEquals(200, send("PUT", "/api/settings/terms", """{"text":"  No returns.\nShipping in 6 days.  "}""").status)
        assertEquals(200, send("PUT", "/api/settings/template", """{"text":"Hi! {name} costs {price}"}""").status)
        assertEquals(200, send("PUT", "/api/settings", """{"ownerMobile":"98 5432-10","includeVideos":true}""").status)
        val v = obj(send("GET", "/api/settings"))
        assertEquals("No returns.\nShipping in 6 days.", v.getString("terms"))
        assertEquals("Hi! {name} costs {price}", v.getString("template"))
        assertEquals("98 543210", v.getString("ownerMobile"))
        assertTrue(v.getBoolean("includeVideos"))
        assertEquals(400, send("PUT", "/api/settings/terms", JSONObject().put("text", "x".repeat(20_001)).toString()).status)
        assertEquals(400, send("PUT", "/api/settings/terms", "{}").status)
    }

    @Test fun ownerMobileKeepsOnlyDigitsPlusAndSpaces() {
        send("PUT", "/api/settings", """{"ownerMobile":"+91 98765-43210 ab"}""")
        assertEquals("+91 9876543210 ", obj(send("GET", "/api/settings")).getString("ownerMobile"))
    }

    @Test fun previewFillsTheTemplate() {
        val p = obj(send("POST", "/api/template-preview", """{"template":"{name} ({code}) {price}"}""")).getString("preview")
        assertEquals("Soft Georgette saree (AB1234) \u20B9950", p)
    }

    private fun downloadBackup(): ByteArray {
        val info = obj(send("POST", "/api/backup/prepare"))
        val out = java.io.ByteArrayOutputStream()
        for (n in 0 until info.getInt("parts")) out.write(call("GET", "/api/backup/part", query = mapOf("n" to "$n")).body)
        assertEquals(info.getLong("size"), out.size().toLong())
        assertTrue(info.getString("name").startsWith("saayu-backup-"))
        return out.toByteArray()
    }

    @Test fun backupDownloadsAsAZipWithTheDatabase() {
        runBlocking { db.wholesalerDao().insert(Wholesaler(name = "Mauli Textiles")) }
        val zip = downloadBackup()
        val names = ZipInputStream(zip.inputStream()).use { z -> generateSequence { z.nextEntry }.map { it.name }.toList() }
        assertTrue(names.contains("saayu.db"))
        // The laptop's copy is noted apart, and only once all of it has arrived. It is never the verified backup.
        assertEquals(0, obj(send("GET", "/api/settings")).getLong("lastLaptopDownload"))
        assertEquals(409, send("POST", "/api/backup/done", """{"size":${zip.size - 1}}""").status)
        assertEquals(0, obj(send("GET", "/api/settings")).getLong("lastLaptopDownload"))
        assertEquals(200, send("POST", "/api/backup/done", """{"size":${zip.size}}""").status)
        assertTrue(obj(send("GET", "/api/settings")).getLong("lastLaptopDownload") > 0)
        assertEquals(0, obj(send("GET", "/api/settings")).getLong("lastBackup"))
        assertEquals(404, call("GET", "/api/backup/part", query = mapOf("n" to "5")).status)
        send("DELETE", "/api/backup")
        assertEquals(404, call("GET", "/api/backup/part", query = mapOf("n" to "0")).status)
    }

    @Test fun restoreBringsBackTheBackedUpData() {
        runBlocking { db.wholesalerDao().insert(Wholesaler(name = "Before")) }
        val zip = downloadBackup()
        runBlocking { db.wholesalerDao().insert(Wholesaler(name = "After")) }
        // upload in two parts
        val half = zip.size / 2
        assertEquals(200, call("POST", "/api/restore/part", zip.copyOfRange(0, half), mapOf("n" to "0")).status)
        assertEquals(409, call("POST", "/api/restore/part", zip.copyOfRange(half, zip.size), mapOf("n" to "5")).status)
        assertEquals(200, call("POST", "/api/restore/part", zip.copyOfRange(half, zip.size), mapOf("n" to "1")).status)
        assertEquals(409, send("POST", "/api/restore/inspect", """{"size":${zip.size - 1}}""").status)
        assertEquals("preview", obj(send("POST", "/api/restore/inspect", """{"size":${zip.size}}""")).getString("state"))
        // The laptop cannot confirm before the phone has made and checked the safety backup.
        assertEquals(409, send("POST", "/api/restore/confirm", """{"replace":true}""").status)
        assertEquals(true, obj(send("POST", "/api/restore/safety", "{}")).getBoolean("awaitingPhone"))
        assertEquals(1, asked)
        assertEquals(409, send("POST", "/api/restore/confirm", """{"replace":true}""").status)
        runBlocking { restore.safety(FileTarget(File(context.cacheDir, "safety-${System.nanoTime()}.zip"))) }
        assertEquals("safety", obj(call("GET", "/api/restore/status")).getString("state"))
        assertEquals(400, send("POST", "/api/restore/confirm", "{}").status)
        assertEquals(0, restored)
        assertEquals(200, send("POST", "/api/restore/confirm", """{"replace":true}""").status)
        assertEquals(1, restored)
        db.close()
        assertEquals(RestoreStartup.Outcome.RESTORED, RestoreStartup.run(context))
        val reopened = openDb()
        val names = runBlocking { reopened.wholesalerDao().getActive().map { it.name } }
        reopened.close()
        assertEquals(listOf("Before"), names)
    }

    @Test fun cancellingFromTheLaptopChangesNothing() {
        runBlocking { db.wholesalerDao().insert(Wholesaler(name = "Keep")) }
        val zip = downloadBackup()
        call("POST", "/api/restore/part", zip, mapOf("n" to "0"))
        send("POST", "/api/restore/inspect", """{"size":${zip.size}}""")
        send("POST", "/api/restore/safety", "{}")
        assertEquals(200, send("DELETE", "/api/restore").status)
        assertEquals("idle", obj(call("GET", "/api/restore/status")).getString("state"))
        assertEquals(409, send("POST", "/api/restore/confirm", """{"replace":true}""").status)
        db.close()
        assertEquals(RestoreStartup.Outcome.NOTHING, RestoreStartup.run(context))
        assertEquals(0, restored)
    }

    @Test fun aFileThatIsNotABackupIsRefusedAndNothingChanges() {
        runBlocking { db.wholesalerDao().insert(Wholesaler(name = "Keep")) }
        val junk = "this is not a zip".toByteArray()
        call("POST", "/api/restore/part", junk, mapOf("n" to "0"))
        assertEquals(400, send("POST", "/api/restore/inspect", """{"size":${junk.size}}""").status)
        assertEquals(0, restored)
        assertEquals(listOf("Keep"), runBlocking { db.wholesalerDao().getActive().map { it.name } })
        // a zip without the database inside
        val zipBytes = java.io.ByteArrayOutputStream().also { b -> java.util.zip.ZipOutputStream(b).use { z -> z.putNextEntry(java.util.zip.ZipEntry("hello.txt")); z.write(1); z.closeEntry() } }.toByteArray()
        call("POST", "/api/restore/part", zipBytes, mapOf("n" to "0"))
        assertEquals(400, send("POST", "/api/restore/inspect", """{"size":${zipBytes.size}}""").status)
        assertEquals(listOf("Keep"), runBlocking { db.wholesalerDao().getActive().map { it.name } })
    }

    @Test fun uploadPartsMayBeLargerThanJsonButNotThanAPart() {
        assertTrue(app.maxBody("POST", "/api/restore/part") >= SettingsApi.PART)
        assertEquals(WebApp.MAX_JSON, app.maxBody("POST", "/api/settings/terms"))
    }
}
