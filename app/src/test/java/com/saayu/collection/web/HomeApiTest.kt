package com.saayu.collection.web

import com.saayu.collection.data.AppDatabase
import com.saayu.collection.data.Customer
import com.saayu.collection.data.HomeService
import com.saayu.collection.data.InMemoryDatabaseTest
import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.Payment
import com.saayu.collection.data.PaymentDirection
import com.saayu.collection.data.Saree
import com.saayu.collection.data.SareeOrder
import com.saayu.collection.data.Wholesaler
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class HomeApiTest {
    private lateinit var db: AppDatabase
    private lateinit var app: WebApp

    @Before fun setUp() {
        db = InMemoryDatabaseTest.newDb()
        app = WebApp({ null }, handlers = listOf(HomeApi(HomeService(db))))
    }

    @After fun tearDown() = db.close()

    private fun home(query: Map<String, String> = emptyMap()): HttpResponse = runBlocking {
        app.signedIn(HttpRequest("GET", "/api/home", query, mapOf("host" to "192.168.1.5:8080"), ByteArray(0), "192.168.1.8"))
    }

    private fun order(w: Long, wholesale: Int, status: OrderStatus, sent: Boolean, paidIn: Int = 0, paidOut: Int = 0, delivered: Boolean = false) = runBlocking {
        val s = db.sareeDao().insert(Saree(wholesalerId = w, name = "S$wholesale", wholesalePrice = wholesale, margin = 100))
        val c = db.customerDao().insert(Customer(name = "A"))
        val now = System.currentTimeMillis()
        val o = db.orderDao().insert(SareeOrder(customerId = c, sareeId = s, sellingPrice = wholesale + 100, wholesalePrice = wholesale, status = status,
            sentToWholesalerAt = if (sent) now else null, deliveredAt = if (delivered) now else null))
        if (paidIn > 0) db.paymentDao().insert(Payment(orderId = o, direction = PaymentDirection.IN, amount = paidIn))
        if (paidOut > 0) db.paymentDao().insert(Payment(orderId = o, direction = PaymentDirection.OUT, amount = paidOut))
    }

    @Test fun emptyShopIsAllCaughtUp() {
        val j = JSONObject(String(home().body))
        assertEquals(0, j.getInt("owed")); assertEquals(true, j.getBoolean("allCaughtUp")); assertEquals(0, j.getInt("cartCount"))
    }

    @Test fun numbersFollowTheWholesalerAndThePeriod() {
        val a = runBlocking { db.wholesalerDao().insert(Wholesaler(name = "A")) }
        val b = runBlocking { db.wholesalerDao().insert(Wholesaler(name = "B")) }
        order(a, 500, OrderStatus.SENT_TO_WHOLESALER, sent = true, paidIn = 600, paidOut = 200)
        order(b, 300, OrderStatus.SENT_TO_WHOLESALER, sent = true, paidIn = 400)
        order(a, 400, OrderStatus.DELIVERED, sent = true, paidIn = 500, paidOut = 400, delivered = true)
        val all = JSONObject(String(home(mapOf("wholesaler" to "0")).body))
        assertEquals(600, all.getInt("owed"))          // 300 + 300 + 0
        assertEquals(3, all.getInt("ordersPlaced"))
        assertEquals(100, all.getInt("deliveredProfit"))
        assertEquals(1500, all.getInt("received"))
        assertEquals(200, all.getInt("unrealisedProfit")); assertEquals(2, all.getInt("undeliveredOrders"))
        val onlyA = JSONObject(String(home(mapOf("wholesaler" to "$a", "period" to "TODAY")).body))
        assertEquals(300, onlyA.getInt("owed"))
        assertEquals(2, onlyA.getInt("ordersPlaced"))
        assertEquals(1100, onlyA.getInt("received"))
        assertEquals(600, onlyA.getInt("paidOut"))
        assertEquals(400, JSONObject(String(home(mapOf("wholesaler" to "$b")).body)).getInt("received"))
    }

    @Test fun unknownPeriodIsRefused() = assertEquals(400, home(mapOf("period" to "YEAR")).status)

    @Test fun cartCountSumsQuantities() {
        runBlocking {
            val w = db.wholesalerDao().insert(Wholesaler(name = "A"))
            val s = db.sareeDao().insert(Saree(wholesalerId = w, name = "x", wholesalePrice = 100, margin = 50))
            db.cartDao().insert(com.saayu.collection.data.CartItem(sareeId = s, colorName = "Red", quantity = 2, unitPrice = 150))
        }
        assertEquals(2, JSONObject(String(home().body)).getInt("cartCount"))
    }
}
