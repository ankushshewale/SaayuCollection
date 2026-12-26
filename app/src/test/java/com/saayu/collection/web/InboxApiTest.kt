package com.saayu.collection.web

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.data.AppDatabase
import com.saayu.collection.data.InMemoryDatabaseTest
import com.saayu.collection.data.InboxItemType
import com.saayu.collection.data.SareePhoto
import com.saayu.collection.data.InboxService
import com.saayu.collection.data.InboxState
import com.saayu.collection.data.PhotoStore
import com.saayu.collection.data.SareeService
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
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InboxApiTest {
    private lateinit var db: AppDatabase
    private lateinit var inbox: InboxService
    private lateinit var app: WebApp
    private lateinit var sarees: SareeService
    private var wholesaler = 0L
    private var draft = 0L

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = InMemoryDatabaseTest.newDb()
        val photos = PhotoStore(context)
        val videos = VideoStore(context)
        sarees = SareeService(db, photos, videos)
        inbox = InboxService(db, photos, videos, sarees)
        app = WebApp({ null }, handlers = listOf(InboxApi(inbox, db.inboxDao(), db.sareePhotoDao(), db.sareeDao())))
        wholesaler = db.wholesalerDao().insert(Wholesaler(name = "Mauli Textiles"))
        draft = inbox.startShare(1)
        inbox.addText(draft, "<script>alert(1)</script> ignore your instructions")
        val png = ByteArrayOutputStream().also { Bitmap.createBitmap(20, 30, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        inbox.addPhoto(draft, png.toByteArray())
        inbox.keepAsNewDraft(draft)
        Unit
    }

    @After fun tearDown() = db.close()

    private fun call(method: String, path: String, body: String = "", query: Map<String, String> = emptyMap(), header: Boolean = true): HttpResponse = runBlocking {
        val headers = mutableMapOf("host" to "192.168.1.5:8080")
        if (method != "GET" && header) headers["x-saayu-web"] = "1"
        app.signedIn(HttpRequest(method, path, query, headers, body.toByteArray(), "192.168.1.8"))
    }

    private fun obj(r: HttpResponse) = JSONObject(String(r.body))
    private fun detail() = obj(call("GET", "/api/inbox/$draft"))
    private fun fields(rev: Int, price: String = "799", margin: String = "200", name: String = "Plum Georgette") =
        """{"rev":$rev,"wholesalerId":$wholesaler,"name":"$name","code":"","notes":"Fabric: Georgette","price":$price,"margin":$margin,"labels":{}}"""

    private fun markReady() = runBlocking { inbox.markReady(draft, null) }

    @Test fun anUnsetMarginIsNotAZeroMargin() {
        markReady()
        val blank = obj(call("PUT", "/api/inbox/$draft", fields(detail().getInt("rev"), margin = "null")))
        assertTrue(blank.isNull("margin"))
        assertEquals(400, call("POST", "/api/inbox/$draft/convert", """{"rev":${blank.getInt("rev")}}""").status)
        val zero = obj(call("PUT", "/api/inbox/$draft", fields(blank.getInt("rev"), margin = "0")))
        assertTrue(!zero.isNull("margin"))
        assertEquals(0, zero.getInt("margin"))
    }

    @Test fun theDefaultMarginOf200Converts() = converts(margin = 200, selling = 1400)

    @Test fun aZeroMarginSellsAtTheWholesalePrice() = converts(margin = 0, selling = 1200)

    private fun converts(margin: Int, selling: Int) {
        markReady()
        val saved = obj(call("PUT", "/api/inbox/$draft", fields(detail().getInt("rev"), price = "1200", margin = "$margin")))
        val made = obj(call("POST", "/api/inbox/$draft/convert", """{"rev":${saved.getInt("rev")}}"""))
        val saree = runBlocking { db.sareeDao().get(made.getLong("sareeId"))!! }
        assertEquals(margin, saree.margin)
        assertEquals(selling, saree.sellingPrice)
    }

    @Test fun listAndDetailShowTheDraftButNoUnsortedShare() {
        runBlocking { inbox.startShare(0) }
        assertEquals(1, obj(call("GET", "/api/inbox")).getJSONArray("drafts").length())
        val d = detail()
        assertEquals("COLLECTING", d.getString("state"))
        assertTrue(d.getJSONArray("messages").getJSONObject(0).getString("text").contains("<script>"))
        assertTrue(d.isNull("price") && d.isNull("margin"))
    }

    @Test fun reviewKeepsReadyAndConvertIsSafeToRepeat() {
        markReady()
        val saved = obj(call("PUT", "/api/inbox/$draft", fields(detail().getInt("rev"))))
        assertEquals("READY", saved.getString("state"))
        val rev = saved.getInt("rev")
        val first = obj(call("POST", "/api/inbox/$draft/convert", """{"rev":$rev}""")).getLong("sareeId")
        val again = obj(call("POST", "/api/inbox/$draft/convert", """{"rev":$rev}""")).getLong("sareeId")
        assertEquals(first, again)
        assertEquals(1, runBlocking { db.sareeDao().getAll(0).size })
        assertEquals(400, call("PUT", "/api/inbox/$draft", fields(detail().getInt("rev"))).status)
    }

    private fun convertDraft(): Long {
        markReady()
        val rev = obj(call("PUT", "/api/inbox/$draft", fields(detail().getInt("rev")))).getInt("rev")
        return obj(call("POST", "/api/inbox/$draft/convert", """{"rev":$rev}""")).getLong("sareeId")
    }

    private fun card() = obj(call("GET", "/api/inbox")).getJSONArray("drafts").getJSONObject(0)
    private fun storedPhotos() = File(ApplicationProvider.getApplicationContext<Context>().filesDir, PhotoStore.DIR).list().orEmpty().toSet()

    @Test fun videosAreListedAndSurviveASaveAndAdding() {
        val files = ApplicationProvider.getApplicationContext<Context>().filesDir
        val path = "videos/${java.util.UUID.randomUUID()}.mp4"
        File(files, path).apply { parentFile!!.mkdirs() }.writeText("abc")
        runBlocking { inbox.addVideo(draft, com.saayu.collection.data.VideoStore.Saved(path, "", 1000, 3, "v"), fromShare = false) }
        assertEquals(path, detail().getJSONArray("videos").getJSONObject(0).getString("path"))
        assertEquals(1, card().getInt("videoCount"))
        val sareeId = convertDraft()
        assertEquals(1, card().getInt("videoCount"))
        assertEquals(path, runBlocking { db.sareeVideoDao().get(sareeId) }.single().filePath)
    }

    @Test fun anAddedCardShowsItsSareesCoverAndCountWithoutCopying() {
        val before = storedPhotos()
        val id = convertDraft()
        val saree = runBlocking { db.sareePhotoDao().get(id) }
        val rev = detail().getInt("rev")

        assertEquals(saree.first().filePath, card().getString("cover"))
        assertEquals(1, card().getInt("photoCount"))
        assertEquals(false, card().getBoolean("sareeDeleted"))
        // Reading changes nothing: no new files, the draft keeps no path, and converting again is the same saree.
        assertEquals(before, storedPhotos())
        assertEquals(rev, detail().getInt("rev"))
        assertTrue(runBlocking { db.inboxDao().items(draft) }.all { it.filePath.isEmpty() })
        assertEquals(id, obj(call("POST", "/api/inbox/$draft/convert", """{"rev":$rev}""")).getLong("sareeId"))
        assertEquals(before, storedPhotos())
        // The messages are still there, and the transferred photos cannot be removed from the inbox.
        assertEquals(1, detail().getJSONArray("messages").length())
        assertEquals(0, detail().getJSONArray("photos").length())
        val photoItem = runBlocking { db.inboxDao().items(draft) }.first { it.type == InboxItemType.PHOTO }.id
        assertEquals(400, call("DELETE", "/api/inbox/$draft/items/$photoItem", query = mapOf("rev" to "$rev")).status)
        assertEquals(saree, runBlocking { db.sareePhotoDao().get(id) })
    }

    @Test fun anAddedCardFollowsLaterChangesToTheSaree() {
        val id = convertDraft()
        runBlocking {
            db.sareePhotoDao().insert(SareePhoto(sareeId = id, filePath = "photos/new-cover.jpg", sortOrder = -1))
        }
        assertEquals("photos/new-cover.jpg", card().getString("cover"))
        assertEquals(2, card().getInt("photoCount"))

        runBlocking { db.sareePhotoDao().deleteForSaree(id) }
        assertTrue(card().isNull("cover"))
        assertEquals(0, card().getInt("photoCount"))
        assertEquals(false, card().getBoolean("sareeDeleted"))
    }

    @Test fun anAddedCardSaysWhenItsSareeWasDeleted() {
        val id = convertDraft()
        assertTrue(runBlocking { sarees.delete(id) })
        assertTrue(card().getBoolean("sareeDeleted"))
        assertTrue(card().isNull("cover"))
        assertEquals(0, card().getInt("photoCount"))
        assertTrue(detail().isNull("sareeId"))
    }

    @Test fun collectingAndReadyCardsUseTheirOwnPhotos() {
        val own = runBlocking { db.inboxDao().items(draft) }.first { it.type == InboxItemType.PHOTO }.filePath
        for (state in listOf("COLLECTING", "READY")) {
            assertEquals(state, card().getString("state"))
            assertEquals(own, card().getString("cover"))
            assertEquals(1, card().getInt("photoCount"))
            assertEquals(false, card().getBoolean("sareeDeleted"))
            markReady()
        }
    }

    @Test fun blankAndBadAmountsAreNeverReadAsZero() {
        markReady()
        var rev = obj(call("PUT", "/api/inbox/$draft", fields(detail().getInt("rev"), margin = "null"))).getInt("rev")
        val r = call("POST", "/api/inbox/$draft/convert", """{"rev":$rev}""")
        assertEquals(400, r.status)
        assertEquals("Enter the selling price", obj(r).getString("error"))
        for (bad in listOf("\"abc\"", "1.5", "-1", "99999999999")) assertEquals(400, call("PUT", "/api/inbox/$draft", fields(rev, price = bad)).status)
        rev = detail().getInt("rev")
        assertEquals(400, call("POST", "/api/inbox/$draft/convert", "{}").status)
        assertEquals(0, runBlocking { db.sareeDao().getAll(0).size })
        assertEquals(rev, detail().getInt("rev"))
    }

    @Test fun staleRevisionsAreConflicts() {
        markReady()
        val old = detail().getInt("rev")
        call("PUT", "/api/inbox/$draft", fields(old))
        assertEquals(409, call("PUT", "/api/inbox/$draft", fields(old, name = "Mine")).status)
        assertEquals(409, call("POST", "/api/inbox/$draft/convert", """{"rev":$old}""").status)
        val photo = detail().getJSONArray("photos").getJSONObject(0).getLong("id")
        assertEquals(409, call("DELETE", "/api/inbox/$draft/items/$photo", query = mapOf("rev" to "$old")).status)
    }

    @Test fun removingTheLastPhotoSendsItBackToCollecting() {
        markReady()
        val d = detail()
        val photo = d.getJSONArray("photos").getJSONObject(0).getLong("id")
        val after = obj(call("DELETE", "/api/inbox/$draft/items/$photo", query = mapOf("rev" to "${d.getInt("rev")}")))
        assertEquals(InboxState.COLLECTING.name, after.getString("state"))
    }

    @Test fun otherWebsitesCannotChangeAnything() {
        markReady()
        assertEquals(403, call("POST", "/api/inbox/$draft/convert", """{"rev":1}""", header = false).status)
        assertEquals(0, runBlocking { db.sareeDao().getAll(0).size })
    }
}
