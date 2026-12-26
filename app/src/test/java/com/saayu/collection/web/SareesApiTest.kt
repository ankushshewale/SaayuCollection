package com.saayu.collection.web

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.data.AppDatabase
import com.saayu.collection.data.InMemoryDatabaseTest
import com.saayu.collection.data.PhotoStore
import com.saayu.collection.data.SareeService
import com.saayu.collection.data.VideoStore
import com.saayu.collection.data.WebUploads
import com.saayu.collection.data.Wholesaler
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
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
import java.io.File
import java.util.UUID
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SareesApiTest {
    private lateinit var db: AppDatabase
    private lateinit var photos: PhotoStore
    private lateinit var videoStore: VideoStore
    private lateinit var app: WebApp
    private var w1 = 0L
    private var w2 = 0L

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = InMemoryDatabaseTest.newDb()
        photos = PhotoStore(context)
        val uploads = WebUploads(context)
        videoStore = VideoStore(context)
        val service = SareeService(db, photos, videoStore, uploads)
        app = WebApp({ null }, handlers = listOf(SareesApi(service, photos, db.wholesalerDao(), uploads, videoStore, context.cacheDir, com.saayu.collection.data.ComposeService(db, com.saayu.collection.data.OrderService(db, com.saayu.collection.data.CartStore(db.cartDao(), db.sareeDao())) { "" }) { "" })))
        w1 = db.wholesalerDao().insert(Wholesaler(name = "Mauli Textiles", defaultMargin = 200))
        w2 = db.wholesalerDao().insert(Wholesaler(name = "Rani Silks"))
    }

    @After fun tearDown() = db.close()

    private fun call(method: String, path: String, body: String = "", query: Map<String, String> = emptyMap(), bytes: ByteArray? = null): HttpResponse = runBlocking {
        val headers = mutableMapOf("host" to "192.168.1.5:8080")
        if (method != "GET") headers["x-saayu-web"] = "1"
        app.signedIn(HttpRequest(method, path, query, headers, bytes ?: body.toByteArray(), "192.168.1.8"))
    }

    private fun obj(r: HttpResponse) = JSONObject(String(r.body))
    private fun photoFile(): String {
        val path = "photos/${UUID.randomUUID()}.jpg"
        photos.file(path).apply { parentFile?.mkdirs() }.writeBytes(byteArrayOf(9, 8, 7))
        return path
    }

    private fun create(name: String = "Georgette", code: String = "VK1", photos: List<String> = emptyList(), colors: String = "[]", w: Long = w1): Long {
        val r = call("POST", "/api/sarees", """{"wholesalerId":$w,"name":"$name","code":"$code","price":799,"margin":200,"status":"AVAILABLE","notes":"Soft","photos":${JSONArray(photos)},"colors":$colors}""")
        assertEquals(String(r.body), 200, r.status)
        return obj(r).getLong("id")
    }

    @Test fun theListCarriesWhatTheCatalogueFiltersBy() {
        create(name = "Paithani Silk", code = "VK1", colors = """[{"name":"Rani Pink 2","hex":"#8C002B","source":"MANUAL","photoPath":""}]""")
        create(name = "Party wear", code = "VK2", w = w2)
        val r = obj(call("GET", "/api/sarees"))
        val byCode = r.getJSONArray("sarees").let { a -> (0 until a.length()).map { a.getJSONObject(it) }.associateBy { it.getString("code") } }
        fun strings(a: JSONArray) = (0 until a.length()).map { a.getString(it) }
        assertEquals(listOf("Paithani", "Silk"), strings(byCode.getValue("VK1").getJSONArray("types")))
        assertEquals(listOf("Pink", "Rani Pink"), strings(byCode.getValue("VK1").getJSONArray("colorKeys")))
        assertEquals(listOf("Other"), strings(byCode.getValue("VK2").getJSONArray("types")))
        assertEquals(listOf("No color saved"), strings(byCode.getValue("VK2").getJSONArray("colorKeys")))
        assertTrue("Pink" in strings(r.getJSONArray("basicColors")))
        assertTrue("Paithani" in strings(r.getJSONArray("allTypes")))
    }

    @Test fun createReadUpdateDelete() {
        val p = photoFile()
        val id = create(photos = listOf(p), colors = """[{"name":"Teal","hex":"#0F6B73","source":"SUGGESTED","photoPath":"$p"}]""")
        val d = obj(call("GET", "/api/sarees/$id"))
        assertEquals("Georgette", d.getString("name"))
        assertEquals(999, d.getInt("price"))
        assertEquals(p, d.getJSONArray("photos").getString(0))
        assertEquals("Teal", d.getJSONArray("colors").getJSONObject(0).getString("name"))
        assertTrue(d.getString("message").contains("Georgette"))
        assertTrue(d.getString("message").contains("999"))
        assertFalse(d.getString("caption").contains("999"))
        // list
        val list = obj(call("GET", "/api/sarees")).getJSONArray("sarees")
        assertEquals(1, list.length())
        assertEquals(p, list.getJSONObject(0).getString("cover"))
        // update with the right version
        val rev = d.getString("rev")
        val ok = call("PUT", "/api/sarees/$id", """{"wholesalerId":$w1,"name":"Renamed","code":"VK1","price":700,"margin":100,"status":"SOLD_OUT","notes":"","photos":["$p"],"colors":[],"rev":"$rev"}""")
        assertEquals(200, ok.status)
        assertEquals("Renamed", obj(call("GET", "/api/sarees/$id")).getString("name"))
        // the same old version again is refused
        val stale = call("PUT", "/api/sarees/$id", """{"wholesalerId":$w1,"name":"Late","code":"VK1","price":700,"margin":100,"status":"AVAILABLE","notes":"","photos":["$p"],"colors":[],"rev":"$rev"}""")
        assertEquals(409, stale.status)
        assertEquals("Renamed", obj(call("GET", "/api/sarees/$id")).getString("name"))
        // delete
        assertEquals(200, call("DELETE", "/api/sarees/$id").status)
        assertEquals(404, call("GET", "/api/sarees/$id").status)
        assertFalse(photos.file(p).exists())
        assertEquals(404, call("DELETE", "/api/sarees/$id").status)
    }

    @Test fun updateNeedsTheVersion() {
        val id = create()
        val r = call("PUT", "/api/sarees/$id", """{"wholesalerId":$w1,"name":"X","price":1,"margin":0,"photos":[],"colors":[]}""")
        assertEquals(400, r.status)
    }

    @Test fun mistakesComeBackAsReadableMessages() {
        val r = call("POST", "/api/sarees", """{"wholesalerId":$w1,"name":"","price":5}""")
        assertEquals(400, r.status)
        assertEquals("Enter the saree name", obj(r).getString("error"))
        assertEquals("Enter the wholesale price", obj(call("POST", "/api/sarees", """{"wholesalerId":$w1,"name":"A"}""")).getString("error"))
        assertEquals(400, call("POST", "/api/sarees", "not json").status)
        assertEquals(0, obj(call("GET", "/api/sarees")).getJSONArray("sarees").length())
    }

    @Test fun duplicateCodeRefusedAndPriceWordsRefused() {
        create(code = "AB1")
        assertEquals(400, call("POST", "/api/sarees", """{"wholesalerId":$w1,"name":"B","code":"ab1","price":5,"margin":0}""").status)
        // a price sent as text is not a number: refused, not turned into 0
        assertEquals(400, call("POST", "/api/sarees", """{"wholesalerId":$w1,"name":"B","code":"zz","price":"abc","margin":0}""").status)
    }

    @Test fun markSoldStatusAndCopy() {
        val a = create(code = "A"); val b = create(code = "B")
        assertEquals(2, obj(call("POST", "/api/sarees/mark-sold", """{"ids":[$a,$b]}""")).getInt("changed"))
        assertEquals("SOLD_OUT", obj(call("GET", "/api/sarees/$a")).getString("status"))
        assertEquals(200, call("POST", "/api/sarees/$a/status", """{"status":"AVAILABLE"}""").status)
        assertEquals(400, call("POST", "/api/sarees/$a/status", """{"status":"NOPE"}""").status)
        assertEquals(404, call("POST", "/api/sarees/9999/status", """{"status":"AVAILABLE"}""").status)
        val copy = call("POST", "/api/sarees/$a/copy", """{"wholesalerId":$w2,"code":"RS1","price":650,"margin":150}""")
        assertEquals(200, copy.status)
        assertEquals(800, obj(call("GET", "/api/sarees/${obj(copy).getLong("id")}")).getInt("price"))
        assertEquals(400, call("POST", "/api/sarees/$a/copy", """{"wholesalerId":$w2,"code":"RS1","price":0,"margin":0}""").status)
        assertEquals(1, obj(call("GET", "/api/sarees", query = mapOf("w" to "$w2"))).getJSONArray("sarees").length())
    }

    @Test fun readsAWhatsAppMessage() {
        val r = obj(call("POST", "/api/parse", """{"text":"Product code : VK4498\nSoft pure Georgette handwork sarees\nNew price 799 /- fix free shipping\nReady stocks"}"""))
        assertEquals("VK4498", r.getString("code"))
        assertEquals(799, r.getInt("price"))
        assertTrue(r.getBoolean("inStock"))
    }

    @Test fun markupToolbarUsesThePhonesRules() {
        val r = obj(call("POST", "/api/markup", """{"text":"Soft silk","start":0,"end":4,"action":"bold"}"""))
        assertEquals("*Soft* silk", r.getString("text"))
        val back = obj(call("POST", "/api/markup", """{"text":"*Soft* silk","start":1,"end":5,"action":"bold"}"""))
        assertEquals("Soft silk", back.getString("text"))
        assertEquals("- a\n- b", obj(call("POST", "/api/markup", """{"text":"a\nb","start":0,"end":3,"action":"bullet"}""")).getString("text"))
        val parsed = obj(call("POST", "/api/markup", """{"text":"*Soft* silk","action":"parse"}"""))
        assertEquals("Soft silk", parsed.getString("text"))
        assertEquals("BOLD", parsed.getJSONArray("spans").getJSONObject(0).getString("kind"))
        assertEquals(400, call("POST", "/api/markup", """{"text":"x","action":"zzz"}""").status)
        // a selection outside the text does not crash
        assertEquals(200, call("POST", "/api/markup", """{"text":"x","start":50,"end":90,"action":"italic"}""").status)
    }

    @Test fun photoEndpointOnlyServesStoredPhotos() {
        val p = photoFile()
        assertEquals(200, call("GET", "/photo", query = mapOf("p" to p)).status)
        for (bad in listOf("../databases/saayu.db", "photos/../../databases/saayu.db", "/etc/passwd", "photos/x.jpg", "photos/${UUID.randomUUID()}.jpg", "")) {
            assertEquals(bad, 404, call("GET", "/photo", query = mapOf("p" to bad)).status)
        }
        // a real file in the app folder that is not a photo path
        File(photos.file("photos/x").parentFile, "..").canonicalFile.resolve("secret.txt").writeText("s")
        assertEquals(404, call("GET", "/photo", query = mapOf("p" to "photos/../secret.txt")).status)
    }

    // Decoding real images needs a device (Robolectric fakes ImageDecoder); that is checked on the emulator.
    @Test fun uploadRefusesAnEmptyBody() {
        assertEquals(400, call("POST", "/api/upload/photo", bytes = ByteArray(0)).status)
    }

    @Test fun discardRemovesAnUnsavedUploadButNotASavedPhoto() {
        val used = photoFile()
        create(photos = listOf(used))
        assertEquals(200, call("POST", "/api/upload/discard", """{"path":"$used"}""").status)
        assertTrue(photos.file(used).exists())
        assertEquals(200, call("POST", "/api/upload/discard", """{"path":"../x"}""").status)
    }

    @Test fun statusZipHasPhotosAndCaptionsWithoutPrice() {
        val a = photoFile(); val b = photoFile()
        val id = create(code = "VK 1/2", photos = listOf(a, b))
        val r = call("GET", "/api/status-zip", query = mapOf("ids" to "$id"))
        assertEquals("application/zip", r.contentType)
        val names = mutableListOf<String>(); var captions = ""
        ZipInputStream(ByteArrayInputStream(r.body)).use { z ->
            generateSequence { z.nextEntry }.forEach { e -> names += e.name; if (e.name == "captions.txt") captions = String(z.readBytes()) }
        }
        assertEquals(listOf("VK_1_2-1.jpg", "VK_1_2-2.jpg", "captions.txt"), names)
        assertTrue(captions.contains("Georgette"))
        assertFalse(captions.contains("999"))
        assertEquals(400, call("GET", "/api/status-zip").status)
    }

    @Test fun statusZipKeepsOnlyTheTickedColors() {
        val a = photoFile(); val b = photoFile()
        val colors = """[{"name":"Red","hex":"#AA0000","source":"MANUAL","photoPath":"$a"},{"name":"Blue","hex":"#0000AA","source":"MANUAL","photoPath":"$b"}]"""
        val id = create(code = "C1", photos = listOf(a, b), colors = colors)
        fun names(query: Map<String, String>): List<String> {
            val r = call("GET", "/api/status-zip", query = query)
            val out = mutableListOf<String>()
            ZipInputStream(ByteArrayInputStream(r.body)).use { z -> generateSequence { z.nextEntry }.forEach { out += it.name } }
            return out
        }
        assertEquals(listOf("C1-2.jpg", "captions.txt"), names(mapOf("ids" to "$id", "colors" to "[\"Blue\"]")))
        assertEquals(listOf("C1-1.jpg", "C1-2.jpg", "captions.txt"), names(mapOf("ids" to "$id")))
        assertEquals(400, call("GET", "/api/status-zip", query = mapOf("ids" to "$id", "colors" to "not json")).status)
    }

    @Test fun everyChangeNeedsOurHeaderAndAHomeHost() = runBlocking {
        val noHeader = app.signedIn(HttpRequest("POST", "/api/sarees", emptyMap(), mapOf("host" to "192.168.1.5"), "{}".toByteArray(), "192.168.1.8"))
        assertEquals(403, noHeader.status)
        val evil = app.signedIn(HttpRequest("GET", "/api/sarees", emptyMap(), mapOf("host" to "evil.com"), ByteArray(0), "192.168.1.8"))
        assertEquals(403, evil.status)
    }

    private fun storedVideo(bytes: ByteArray): String {
        val path = "videos/${UUID.randomUUID()}.mp4"
        videoStore.file(path).apply { parentFile?.mkdirs() }.writeBytes(bytes)
        return path
    }

    @Test fun videoPlaysInRangesAndOnlyStoredFiles() {
        val path = storedVideo(ByteArray(100) { it.toByte() })
        val whole = call("GET", "/video", query = mapOf("p" to path))
        assertEquals(200, whole.status)
        assertEquals(100, whole.body.size)
        val part = HttpResponse::class.java.let {
            runBlocking { app.signedIn(HttpRequest("GET", "/video", mapOf("p" to path), mapOf("host" to "192.168.1.5:8080", "range" to "bytes=10-19"), ByteArray(0), "192.168.1.8")) }
        }
        assertEquals(206, part.status)
        assertEquals(10, part.body.size)
        assertEquals(10, part.body[0].toInt())
        assertEquals("bytes 10-19/100", part.headers["Content-Range"])
        assertEquals(404, call("GET", "/video", query = mapOf("p" to "../databases/x")).status)
        assertEquals(404, call("GET", "/video", query = mapOf("p" to "videos/${UUID.randomUUID()}.mp4")).status)
    }

    @Test fun detailsToCopyLeaveOutPriceLines() = runBlocking {
        val body = JSONObject().put("wholesalerId", w1).put("name", "Silk").put("code", "D1").put("price", 500).put("margin", 100)
            .put("notes", "*Fabric:* Silk\nPrice: 500\nWork: Zari").put("photos", JSONArray().put(photoFile()))
        val saved = call("POST", "/api/sarees", body.toString())
        assertEquals(200, saved.status)
        assertEquals("*Fabric:* Silk\nWork: Zari", obj(call("GET", "/api/sarees/${obj(saved).getLong("id")}")).getString("details"))
    }

    @Test fun videoPartsMustArriveInOrderAndComplete() {
        val id = UUID.randomUUID().toString()
        assertEquals(409, call("POST", "/api/upload/video-part", bytes = ByteArray(5), query = mapOf("id" to id, "n" to "1")).status)
        assertEquals(200, call("POST", "/api/upload/video-part", bytes = ByteArray(5), query = mapOf("id" to id, "n" to "0")).status)
        assertEquals(400, call("POST", "/api/upload/video-part", bytes = ByteArray(5), query = mapOf("id" to "../x", "n" to "0")).status)
        // Says 99 bytes but only 5 arrived.
        assertEquals(409, call("POST", "/api/upload/video-finish", JSONObject().put("id", id).put("size", 99).toString()).status)
        // Complete size but not a video the phone can read.
        assertEquals(400, call("POST", "/api/upload/video-finish", JSONObject().put("id", id).put("size", 5).put("ext", "mp4").toString()).status)
    }

    @Test fun savingWithVideosKeepsThemAndRejectsMissingOnes() = runBlocking {
        val photo = photoFile()
        fun body(videos: JSONArray) = JSONObject().put("wholesalerId", w1).put("name", "Silk").put("code", "V1").put("price", 500).put("margin", 100)
            .put("photos", JSONArray().put(photo)).put("videos", videos).toString()
        val missing = JSONArray().put(JSONObject().put("path", "videos/${UUID.randomUUID()}.mp4").put("thumbPath", "").put("durationMs", 1000).put("sizeBytes", 5))
        assertEquals(400, call("POST", "/api/sarees", body(missing)).status)
        val path = storedVideo(ByteArray(20))
        val ok = JSONArray().put(JSONObject().put("path", path).put("thumbPath", "").put("durationMs", 4000).put("sizeBytes", 20))
        val saved = call("POST", "/api/sarees", body(ok))
        assertEquals(200, saved.status)
        val id = obj(saved).getLong("id")
        val detail = obj(call("GET", "/api/sarees/$id"))
        assertEquals(1, detail.getJSONArray("videos").length())
        assertEquals(path, detail.getJSONArray("videos").getJSONObject(0).getString("path"))
        assertTrue(detail.getJSONArray("videos").getJSONObject(0).getBoolean("onPhone"))
        // Saving again without a videos list (an older page) leaves them alone.
        val again = JSONObject(body(JSONArray())).apply { remove("videos"); put("rev", detail.getString("rev")) }
        assertEquals(200, call("PUT", "/api/sarees/$id", again.toString()).status)
        assertEquals(1, obj(call("GET", "/api/sarees/$id")).getJSONArray("videos").length())
        // Removing it from the list deletes the file.
        val rev = obj(call("GET", "/api/sarees/$id")).getString("rev")
        val none = JSONObject(body(JSONArray())).put("rev", rev)
        assertEquals(200, call("PUT", "/api/sarees/$id", none.toString()).status)
        assertFalse(videoStore.file(path).exists())
    }

    @Test fun postedLogKeepsDatesAndMovesNotPostedToAvailable() = runBlocking {
        val photo = photoFile()
        val body = JSONObject().put("wholesalerId", w1).put("name", "Silk").put("code", "P1").put("price", 500).put("margin", 100)
            .put("photos", JSONArray().put(photo)).toString()
        val id = obj(call("POST", "/api/sarees", body)).getLong("id")
        val before = obj(call("GET", "/api/sarees/$id"))
        assertEquals("NOT_POSTED", before.getString("status"))
        assertEquals(0, before.getJSONArray("posts").length())
        val first = call("POST", "/api/sarees/$id/posted")
        assertEquals(200, first.status)
        assertEquals(1, obj(first).getJSONArray("posts").length())
        assertEquals("AVAILABLE", obj(call("GET", "/api/sarees/$id")).getString("status"))
        // A sold out saree stays sold out when posted again.
        call("POST", "/api/sarees/$id/status", JSONObject().put("status", "SOLD_OUT").toString())
        val second = obj(call("POST", "/api/sarees/$id/posted"))
        assertEquals(2, second.getJSONArray("posts").length())
        assertEquals("SOLD_OUT", obj(call("GET", "/api/sarees/$id")).getString("status"))
        // A wrong entry can be removed, and only on its own saree.
        val entry = second.getJSONArray("posts").getJSONObject(0).getLong("id")
        assertEquals(404, call("DELETE", "/api/sarees/${id + 99}/posts/$entry").status)
        assertEquals(1, obj(call("DELETE", "/api/sarees/$id/posts/$entry")).getJSONArray("posts").length())
        assertEquals(404, call("POST", "/api/sarees/${id + 99}/posted").status)
        // Deleting the saree takes its log with it.
        assertEquals(200, call("DELETE", "/api/sarees/$id").status)
        assertEquals(0, db.statusPostDao().get(id).size)
    }
}
