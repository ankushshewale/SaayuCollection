package com.saayu.collection.web

import com.saayu.collection.data.AppDatabase
import com.saayu.collection.data.Customer
import com.saayu.collection.data.InMemoryDatabaseTest
import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.Payment
import com.saayu.collection.data.PaymentDirection
import com.saayu.collection.data.Saree
import com.saayu.collection.data.SareeOrder
import com.saayu.collection.data.WholesalerService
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WholesalersApiTest {
    private lateinit var db: AppDatabase
    private lateinit var app: WebApp

    @Before fun setUp() {
        db = InMemoryDatabaseTest.newDb()
        app = WebApp({ null }, handlers = listOf(WholesalersApi(WholesalerService(db))))
    }

    @After fun tearDown() = db.close()

    private fun call(method: String, path: String, body: String = ""): HttpResponse = runBlocking {
        val headers = mutableMapOf("host" to "192.168.1.5:8080")
        if (method != "GET") headers["x-saayu-web"] = "1"
        app.signedIn(HttpRequest(method, path, emptyMap(), headers, body.toByteArray(), "192.168.1.8"))
    }

    private fun obj(r: HttpResponse) = JSONObject(String(r.body))
    private fun create(name: String = "Mauli Textiles") = obj(call("POST", "/api/wholesalers", """{"name":"$name","whatsapp":"9811111111","deliveryDays":5,"margin":150,"freeShipping":false}""")).getLong("id")

    /** An order sent to the wholesaler, worth [wholesale] at cost, with [paidOut] already paid. */
    private fun sentOrder(w: Long, wholesale: Int, paidOut: Int = 0, sent: Boolean = true, status: OrderStatus = OrderStatus.SENT_TO_WHOLESALER) = runBlocking {
        val s = db.sareeDao().insert(Saree(wholesalerId = w, name = "Silk$wholesale", wholesalePrice = wholesale, margin = 100))
        val c = db.customerDao().insert(Customer(name = "Asha"))
        val o = db.orderDao().insert(SareeOrder(customerId = c, sareeId = s, sellingPrice = wholesale + 100, wholesalePrice = wholesale, status = status, sentToWholesalerAt = if (sent) System.currentTimeMillis() else null))
        if (paidOut > 0) db.paymentDao().insert(Payment(orderId = o, direction = PaymentDirection.OUT, amount = paidOut))
        o
    }

    /** Confirmed by the supplier and paid for by the customer, so it may be paid. */
    private fun ready(order: Long) = order.also {
        runBlocking {
            val o = db.orderDao().get(it)!!
            db.orderDao().update(o.copy(status = OrderStatus.CONFIRMED))
            db.paymentDao().insert(Payment(orderId = it, direction = PaymentDirection.IN, amount = o.sellingPrice))
        }
    }

    @Test fun anOrderThatMayNotBePaidRefusesTheWholeSave() {
        val w = create()
        val good = ready(sentOrder(w, 500)); val unconfirmed = sentOrder(w, 300)
        assertEquals(409, call("POST", "/api/wholesalers/$w/pay", """{"orderIds":[$good,$unconfirmed],"method":"UPI"}""").status)
        assertEquals(409, call("POST", "/api/wholesalers/$w/pay", """{"orderIds":[$unconfirmed],"method":"UPI"}""").status)
        val l = obj(call("GET", "/api/wholesalers/$w"))
        assertEquals(800, l.getInt("totalOwed"))
        assertEquals(0, l.getJSONArray("history").length())
        assertEquals(500, l.getJSONObject("totals").getInt("payable"))
        assertEquals(300, l.getJSONObject("totals").getInt("confirmation"))
    }

    @Test fun createEditAndValidate() {
        assertEquals(400, call("POST", "/api/wholesalers", """{"name":" "}""").status)
        assertEquals(400, call("POST", "/api/wholesalers", """{"name":"A","deliveryDays":0}""").status)
        assertEquals(400, call("POST", "/api/wholesalers", """{"name":"A","margin":-5}""").status)
        val id = create()
        val d = obj(call("GET", "/api/wholesalers/$id"))
        assertEquals("Mauli Textiles", d.getString("name"))
        assertEquals(5, d.getInt("deliveryDays"))
        assertEquals(false, d.getBoolean("freeShipping"))
        assertEquals(200, call("PUT", "/api/wholesalers/$id", """{"name":"Mauli","whatsapp":"","deliveryDays":7,"margin":100,"freeShipping":true}""").status)
        assertEquals("Mauli", obj(call("GET", "/api/wholesalers/$id")).getString("name"))
        assertEquals(404, call("PUT", "/api/wholesalers/999", """{"name":"X"}""").status)
    }

    @Test fun deletingHasItsOwnRouteAndDeleteStillOnlyArchives() {
        val used = create(); val spare = create("Spare")
        assertEquals("eligible", obj(call("GET", "/api/wholesalers/$spare/delete-check")).getString("result"))
        assertEquals(true, obj(call("POST", "/api/wholesalers/$spare/delete-permanently")).getBoolean("deleted"))
        assertEquals("gone", obj(call("POST", "/api/wholesalers/$spare/delete-permanently")).getString("result"))
        assertEquals("only", obj(call("GET", "/api/wholesalers/$used/delete-check")).getString("result"))
        sentOrder(used, 500)
        val refused = obj(call("POST", "/api/wholesalers/$used/delete-permanently"))
        assertEquals("linked", refused.getString("result"))
        assertEquals(false, refused.getBoolean("deleted"))
        assertEquals(200, call("DELETE", "/api/wholesalers/$used").status)
        assertEquals("linked", obj(call("GET", "/api/wholesalers/$used/delete-check")).getString("result"))
    }

    @Test fun owedCountsOnlySentOrdersAndSkipsCancelledOnes() {
        val w = create(); val other = create("Rani")
        sentOrder(w, 500)
        sentOrder(w, 300, paidOut = 100)
        sentOrder(w, 900, sent = false, status = OrderStatus.PLACED)
        sentOrder(w, 700, status = OrderStatus.CANCELLED)
        sentOrder(other, 200)
        val list = obj(call("GET", "/api/wholesaler-overview")).getJSONArray("wholesalers")
        val owed = (0 until list.length()).associate { list.getJSONObject(it).getString("name") to list.getJSONObject(it).getInt("owed") }
        assertEquals(700, owed["Mauli Textiles"])
        assertEquals(200, owed["Rani"])
        val l = obj(call("GET", "/api/wholesalers/$w"))
        assertEquals(700, l.getInt("totalOwed"))
        assertEquals(2, l.getJSONArray("owing").length())
        assertEquals(4, l.getInt("sareeCount"))
    }

    @Test fun payingSettlesWhatIsOwedOnTheChosenOrdersOnly() {
        val w = create()
        val a = ready(sentOrder(w, 500)); val b = ready(sentOrder(w, 300, paidOut = 100))
        assertEquals(409, call("POST", "/api/wholesalers/$w/pay", """{"orderIds":[],"method":"UPI"}""").status)
        val r = obj(call("POST", "/api/wholesalers/$w/pay", """{"orderIds":[$a],"method":"CASH"}"""))
        assertEquals(500, r.getInt("paid"))
        var l = obj(call("GET", "/api/wholesalers/$w"))
        assertEquals(200, l.getInt("totalOwed"))
        assertEquals(1, l.getJSONArray("owing").length())
        assertEquals(2, l.getJSONArray("history").length())
        assertEquals(600, l.getInt("paidThisMonth"))
        // paying the same order again is refused: nothing is due
        assertEquals(409, call("POST", "/api/wholesalers/$w/pay", """{"orderIds":[$a],"method":"UPI"}""").status)
        // an order of another wholesaler cannot be paid through this one
        val other = create("Rani"); val c = sentOrder(other, 400)
        assertEquals(409, call("POST", "/api/wholesalers/$w/pay", """{"orderIds":[$c],"method":"UPI"}""").status)
        assertEquals(200, call("POST", "/api/wholesalers/$w/pay", """{"orderIds":[$b],"method":"UPI"}""").status)
        l = obj(call("GET", "/api/wholesalers/$w"))
        assertEquals(0, l.getInt("totalOwed"))
        assertEquals(3, l.getJSONArray("history").length())
        assertTrue(l.getJSONArray("history").getJSONObject(0).getLong("paidAt") > 0)
    }

    @Test fun archivedWholesalersAreListedApartAndCannotBeEdited() {
        val w = create(); create("Rani")
        assertEquals(200, call("DELETE", "/api/wholesalers/$w").status)
        assertEquals(404, call("GET", "/api/wholesalers/$w").status)
        assertEquals(404, call("DELETE", "/api/wholesalers/$w").status)
        assertEquals(404, call("PUT", "/api/wholesalers/$w", """{"name":"Back"}""").status)
        val list = obj(call("GET", "/api/wholesaler-overview")).getJSONArray("wholesalers")
        assertEquals(2, list.length())
        assertEquals(mapOf("Mauli Textiles" to true, "Rani" to false), (0 until list.length()).map { list.getJSONObject(it) }.associate { it.getString("name") to it.getBoolean("removed") })
    }

    @Test fun reactivateBringsBackTheSameWholesaler() {
        val w = create()
        assertEquals(400, call("POST", "/api/wholesalers/$w/reactivate", "{}").status)
        assertEquals(400, call("POST", "/api/wholesalers/999/reactivate", "{}").status)
        call("DELETE", "/api/wholesalers/$w")
        assertEquals(200, call("POST", "/api/wholesalers/$w/reactivate", "{}").status)
        assertEquals(150, obj(call("GET", "/api/wholesalers/$w")).getInt("margin"))
    }

    @Test fun archivingFromTheLaptopTellsThePhone() {
        val told = mutableListOf<Long>()
        app = WebApp({ null }, handlers = listOf(WholesalersApi(WholesalerService(db)) { told += it }))
        val w = create()
        call("DELETE", "/api/wholesalers/$w")
        call("DELETE", "/api/wholesalers/$w")
        assertEquals(listOf(w), told)
    }

    @Test fun reactivateNeedsASignIn() {
        val w = create()
        call("DELETE", "/api/wholesalers/$w")
        val headers = mapOf("host" to "192.168.1.5:8080", "x-saayu-web" to "1")
        val r = runBlocking { app.handle(HttpRequest("POST", "/api/wholesalers/$w/reactivate", emptyMap(), headers, "{}".toByteArray(), "192.168.1.8", secure = true)) }
        assertEquals(401, r.status)
        assertTrue(runBlocking { db.wholesalerDao().get(w)!!.isArchived })
    }

    @Test fun anArchivedNameOffersReactivationAndAClashAsksForANewName() {
        val w = create()
        assertEquals(400, call("POST", "/api/wholesalers", """{"name":"mauli  textiles"}""").status)
        call("DELETE", "/api/wholesalers/$w")
        val offer = call("POST", "/api/wholesalers", """{"name":"mauli textiles"}""")
        assertEquals(409, offer.status)
        assertEquals(w, obj(offer).getLong("archivedId"))
        // An older install may already have an active one with the same name.
        runBlocking { db.wholesalerDao().insert(com.saayu.collection.data.Wholesaler(name = "Mauli Textiles")) }
        val clash = call("POST", "/api/wholesalers/$w/reactivate", "{}")
        assertEquals(409, clash.status)
        assertTrue(obj(clash).getBoolean("nameTaken"))
        assertEquals(200, call("POST", "/api/wholesalers/$w/reactivate", """{"name":"Mauli old"}""").status)
        assertEquals("Mauli old", obj(call("GET", "/api/wholesalers/$w")).getString("name"))
    }

    @Test fun accountListsCreditApartFromWhatIsOwed() {
        val w = create()
        sentOrder(w, 900)
        val gone = sentOrder(w, 1100, paidOut = 1100, status = OrderStatus.CANCELLED)
        runBlocking { db.orderDao().update(db.orderDao().get(gone)!!.copy(cancelledAt = 5_000, moneyReviewedAt = 5_000, cancelReason = "Out of stock")) }

        val a = obj(call("GET", "/api/wholesalers/$w/account"))
        assertEquals(1100, a.getInt("credit"))
        assertEquals(900, a.getInt("owed"))
        val source = a.getJSONArray("outstanding").getJSONObject(0)
        assertEquals("Out of stock", source.getString("reason"))
        assertEquals(1100, source.getInt("remaining"))
        assertEquals("ARRIVED", a.getJSONArray("history").getJSONObject(0).getString("kind"))

        call("DELETE", "/api/wholesalers/$w")
        val listed = obj(call("GET", "/api/wholesaler-overview")).getJSONArray("wholesalers").getJSONObject(0)
        assertTrue(listed.getBoolean("removed"))
        assertEquals(1100, listed.getInt("credit"))
        assertTrue(obj(call("GET", "/api/wholesalers/$w/account")).getBoolean("removed"))
        assertEquals(404, call("GET", "/api/wholesalers/999/account").status)
    }
}
