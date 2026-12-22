package com.saayu.collection.web

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.data.AppDatabase
import com.saayu.collection.data.InMemoryDatabaseTest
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InboxApiTest {
    private lateinit var db: AppDatabase
    private lateinit var inbox: InboxService
    private lateinit var app: WebApp
    private var wholesaler = 0L
    private var draft = 0L

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = InMemoryDatabaseTest.newDb()
        val photos = PhotoStore(context)
        val videos = VideoStore(context)
        inbox = InboxService(db, photos, videos, SareeService(db, photos, videos))
        app = WebApp({ null }, handlers = listOf(InboxApi(inbox, db.inboxDao())))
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
        app.handle(HttpRequest(method, path, query, headers, body.toByteArray(), "192.168.1.8"))
    }

    private fun obj(r: HttpResponse) = JSONObject(String(r.body))
    private fun detail() = obj(call("GET", "/api/inbox/$draft"))
    private fun fields(rev: Int, price: String = "799", margin: String = "200", name: String = "Plum Georgette") =
        """{"rev":$rev,"wholesalerId":$wholesaler,"name":"$name","code":"","notes":"Fabric: Georgette","price":$price,"margin":$margin,"labels":{}}"""

    private fun markReady() = runBlocking { inbox.markReady(draft, null) }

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
