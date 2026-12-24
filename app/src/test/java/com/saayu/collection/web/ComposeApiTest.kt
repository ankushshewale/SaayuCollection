package com.saayu.collection.web

import com.saayu.collection.data.AppDatabase
import com.saayu.collection.data.CartStore
import com.saayu.collection.data.ComposeService
import com.saayu.collection.data.InMemoryDatabaseTest
import com.saayu.collection.data.OrderService
import com.saayu.collection.data.Saree
import com.saayu.collection.data.Wholesaler
import com.saayu.collection.domain.share.Audience
import com.saayu.collection.domain.share.ComposeKind
import com.saayu.collection.domain.share.ComposeText
import com.saayu.collection.domain.share.TickMemory
import kotlinx.coroutines.runBlocking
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ComposeApiTest {
    private lateinit var db: AppDatabase
    private lateinit var app: WebApp
    private lateinit var compose: ComposeService
    private var saree = 0L

    @Before fun setUp() = runBlocking {
        db = InMemoryDatabaseTest.newDb()
        compose = ComposeService(db, OrderService(db, CartStore(db.cartDao(), db.sareeDao())) { "9000000000" }) { "9000000000" }
        app = WebApp({ null }, handlers = listOf(ComposeApi(compose)))
        val w = db.wholesalerDao().insert(Wholesaler(name = "Mauli Textiles", whatsappNumber = "9811111111"))
        saree = db.sareeDao().insert(Saree(wholesalerId = w, name = "Silk", code = "S1", notes = "Soft silk", wholesalePrice = 500, margin = 100))
    }

    @After fun tearDown() = db.close()

    private fun request(path: String, body: String) =
        HttpRequest("POST", path, emptyMap(), mapOf("host" to "192.168.1.5:8080", "x-saayu-web" to "1"), body.toByteArray(), "192.168.1.8", secure = true)

    private fun call(path: String, body: String): HttpResponse = runBlocking { app.signedIn(request(path, body)) }
    private fun obj(r: HttpResponse) = JSONObject(String(r.body))

    @Test fun nothingIsAnsweredWithoutASession() = runBlocking {
        listOf("/api/compose", "/api/compose/check").forEach {
            assertEquals(401, app.handle(request(it, """{"kind":"product","ids":[$saree]}""")).status)
        }
    }

    @Test fun theLaptopGetsTheSameWordsAsThePhone() = runBlocking {
        val data = compose.sarees(listOf(saree))
        listOf(ComposeKind.PRODUCT to Audience.STATUS, ComposeKind.PRICE_REPLY to Audience.CUSTOMER).forEach { (kind, audience) ->
            val on = TickMemory.on(ComposeText.ticks(kind, audience, data.input), emptyMap())
            val r = obj(call("/api/compose", """{"kind":"${kind.key}","audience":"${audience.key}","ids":[$saree]}"""))
            assertEquals(ComposeText.text(kind, audience, data.input, on), r.getString("text"))
        }
    }

    @Test fun aRememberedTickChangesTheWords() {
        val r = obj(call("/api/compose", """{"kind":"priceReply","ids":[$saree],"ticks":{"price":false}}"""))
        assertFalse(r.getString("text").contains("600"))
    }

    @Test fun aTypedSupplierNameIsBlocked() {
        val found = obj(call("/api/compose/check", """{"kind":"priceReply","ids":[$saree],"text":"From Mauli Textiles"}""")).getJSONArray("findings")
        assertTrue(found.getJSONObject(0).getBoolean("block"))
    }

    @Test fun aBlockedStatusCaptionIsLeftOutOfTheDownload() = runBlocking {
        db.sareeDao().update(db.sareeDao().get(saree)!!.copy(notes = "Supplied by Mauli Textiles"))
        val caption = ComposeApi.caption(compose, saree, emptyMap())
        assertTrue(caption.contains("left out"))
        assertFalse(caption.contains("Supplied by"))
    }

    @Test fun aMissingSareeIsAnError() = assertEquals(404, call("/api/compose", """{"kind":"product","ids":[999]}""").status)
}
