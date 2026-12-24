package com.saayu.collection.web

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.data.AppDatabase
import com.saayu.collection.data.CartStore
import com.saayu.collection.data.Customer
import com.saayu.collection.data.HomeService
import com.saayu.collection.data.InMemoryDatabaseTest
import com.saayu.collection.data.OrderService
import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.Payment
import com.saayu.collection.data.PaymentDirection
import com.saayu.collection.data.PhotoStore
import com.saayu.collection.data.Saree
import com.saayu.collection.data.SareeColor
import com.saayu.collection.data.SareeOrder
import com.saayu.collection.data.SareePhoto
import com.saayu.collection.data.SareeService
import com.saayu.collection.data.VideoStore
import com.saayu.collection.data.Wholesaler
import com.saayu.collection.data.WholesalerService
import com.saayu.collection.data.WebUploads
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

/** A big shop: 500 sarees with photos and colors, 400 orders. The list pages must stay quick and small. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class BigCatalogueTest {
    private lateinit var db: AppDatabase
    private lateinit var app: WebApp

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = InMemoryDatabaseTest.newDb()
        val photos = PhotoStore(context)
        val uploads = WebUploads(context)
        val cart = CartStore(db.cartDao(), db.sareeDao())
        app = WebApp({ null }, handlers = listOf(
            SareesApi(SareeService(db, photos, VideoStore(context), uploads), photos, db.wholesalerDao(), uploads, compose = com.saayu.collection.data.ComposeService(db, com.saayu.collection.data.OrderService(db, com.saayu.collection.data.CartStore(db.cartDao(), db.sareeDao())) { "" }) { "" }),
            OrdersApi(OrderService(db, cart) { "" }, photos),
            WholesalerApiHolder.api(db), HomeApi(HomeService(db)),
        ))
        val w = db.wholesalerDao().insert(Wholesaler(name = "Mauli Textiles"))
        val c = db.customerDao().insert(Customer(name = "Asha"))
        val now = System.currentTimeMillis()
        db.runInTransaction {
            runBlocking {
                repeat(500) { i ->
                    val s = db.sareeDao().insert(Saree(wholesalerId = w, name = "Silk saree number $i with a long name", code = "C$i", wholesalePrice = 800 + i, margin = 200, notes = "Pure silk\nWith blouse piece\nZari border"))
                    repeat(3) { p -> db.sareePhotoDao().insert(SareePhoto(sareeId = s, filePath = "photos/${i}_$p.jpg", sortOrder = p)) }
                    repeat(2) { k -> db.sareeColorDao().insert(SareeColor(sareeId = s, colorName = "Color $k", colorHex = "#7A1F4B", photoPath = "photos/${i}_$k.jpg")) }
                    if (i < 400) {
                        val o = db.orderDao().insert(SareeOrder(customerId = c, sareeId = s, sellingPrice = 1000 + i, wholesalePrice = 800 + i, status = OrderStatus.SENT_TO_WHOLESALER, sentToWholesalerAt = now))
                        db.paymentDao().insert(Payment(orderId = o, direction = PaymentDirection.IN, amount = 1000 + i))
                    }
                }
            }
        }
    }

    @After fun tearDown() = db.close()

    private fun get(path: String): Triple<Int, Int, Long> {
        val t = System.nanoTime()
        val r = runBlocking { app.signedIn(HttpRequest("GET", path, emptyMap(), mapOf("host" to "192.168.1.5:8080"), ByteArray(0), "192.168.1.8")) }
        return Triple(r.status, r.body.size, (System.nanoTime() - t) / 1_000_000)
    }

    @Test fun listPagesAreQuickAndSmall() {
        get("/api/sarees") // warm up the database and the JIT once
        for ((path, maxKb) in listOf("/api/sarees" to 400, "/api/orders" to 400, "/api/home" to 2, "/api/wholesaler-overview" to 2)) {
            val (status, bytes, ms) = get(path)
            println("PERF $path: $ms ms, ${bytes / 1024} KB")
            assertEquals(path, 200, status)
            assertTrue("$path is ${bytes / 1024} KB", bytes <= maxKb * 1024)
            assertTrue("$path took $ms ms", ms < 1500)
        }
    }

    @Test fun listHasEverySaree() {
        val arr = JSONObject(String(runBlocking { app.signedIn(HttpRequest("GET", "/api/sarees", emptyMap(), mapOf("host" to "192.168.1.5:8080"), ByteArray(0), "192.168.1.8")) }.body)).getJSONArray("sarees")
        assertEquals(500, arr.length())
    }
}

private object WholesalerApiHolder {
    fun api(db: AppDatabase): ApiHandler = WholesalersApi(WholesalerService(db))
}
