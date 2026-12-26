package com.saayu.collection.web

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.data.*
import com.saayu.collection.domain.LabelRead
import com.saayu.collection.domain.LogoChoice
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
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
class ShippingApiTest {
    private lateinit var db: AppDatabase
    private lateinit var shipping: ShippingService
    private lateinit var app: WebApp
    private var order = 0L
    private var saree = 0L
    private lateinit var photoStore: PhotoStore

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = InMemoryDatabaseTest.newDb()
        val photos = PhotoStore(context)
        val videos = VideoStore(context)
        val orders = OrderService(db, CartStore(db.cartDao(), db.sareeDao()))
        val inbox = InboxService(db, photos, videos, SareeService(db, photos, videos))
        shipping = ShippingService(db, orders, ParcelStore(context), inbox, { _, _ ->
            LabelRead(listOf("1000000017"), "SHREE ANJANI COURIER\n1000000017\nMeera Example 9000000002 422999")
        })
        app = WebApp({ null }, handlers = listOf(OrdersApi(orders, photos, shipping, LogoStamp(context)), ShippingApi(shipping, db.shippingDao(), db.inboxDao(), LogoStamp(context))))
        photoStore = photos
        val wholesaler = db.wholesalerDao().insert(Wholesaler(name = "Demo Wholesaler"))
        saree = db.sareeDao().insert(Saree(wholesalerId = wholesaler, name = "Demo Silk", wholesalePrice = 500, margin = 100))
        val customer = db.customerDao().insert(Customer(name = "Meera Example", mobile = "9000000002"))
        order = db.orderDao().insert(
            SareeOrder(
                customerId = customer, sareeId = saree, sellingPrice = 600, wholesalePrice = 500, status = OrderStatus.CONFIRMED,
                shipName = "Meera Example", shipMobile = "9000000002", shipAddress = "4 Mock Road", shipPincode = "422999",
            ),
        )
        db.paymentDao().insert(Payment(orderId = order, direction = PaymentDirection.OUT, amount = 500))
        db.paymentDao().insert(Payment(orderId = order, direction = PaymentDirection.IN, amount = 600))
        Unit
    }

    @After fun tearDown() = db.close()

    private fun call(method: String, path: String, body: ByteArray = ByteArray(0), query: Map<String, String> = emptyMap(), header: Boolean = true): HttpResponse = runBlocking {
        val headers = mutableMapOf("host" to "192.168.1.5:8080")
        if (method != "GET" && header) headers["x-saayu-web"] = "1"
        app.signedIn(HttpRequest(method, path, query, headers, body, "192.168.1.8"))
    }

    private fun post(path: String, json: JSONObject) = call("POST", path, json.toString().toByteArray())
    private fun obj(r: HttpResponse) = JSONObject(String(r.body))

    private val picture: ByteArray = ByteArrayOutputStream()
        .also { Bitmap.createBitmap(20, 30, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    private fun upload(): Long {
        val id = obj(call("POST", "/api/upload/parcel", picture)).getLong("id")
        runBlocking { shipping.readPending() }
        return id
    }

    @Test fun nothingIsAnsweredWithoutASessionOrTheActionHeader() = runBlocking {
        val paths = listOf("/api/shipping", "/api/shipping/count", "/api/shipping/photo/1", "/api/shipping/order/$order")
        paths.forEach { p ->
            val r = app.handle(HttpRequest("GET", p, emptyMap(), mapOf("host" to "192.168.1.5:8080"), ByteArray(0), "192.168.1.8", secure = true))
            assertEquals(p, 401, r.status)
        }
        assertEquals(403, call("POST", "/api/upload/parcel", picture, header = false).status)
    }

    @Test fun uploadReviewConfirmAndUndo() {
        val id = upload()
        val board = obj(call("GET", "/api/shipping", query = mapOf("parcel" to "$id", "picks" to "$order")))
        val parcel = board.getJSONArray("pending").getJSONObject(0)
        assertEquals("1000000017", parcel.getString("docket"))
        assertEquals(order, parcel.getLong("preselected"))
        assertTrue(board.getJSONObject("check").isNull("blocker"))
        val key = board.getJSONArray("ready").getJSONObject(0).getString("key")
        val photo = parcel.getJSONArray("photos").getLong(0)

        val original = call("GET", "/api/shipping/photo/$photo", query = mapOf("download" to "1"))
        assertArrayEquals(picture, original.body)

        val stale = JSONObject().put("rev", 0).put("picks", JSONArray().put(JSONObject().put("id", order).put("key", key)))
        assertEquals(409, post("/api/shipping/parcel/$id/confirm", stale).status)
        assertEquals(200, post("/api/shipping/parcel/$id/confirm", stale.put("rev", parcel.getInt("rev"))).status)

        val shipment = obj(call("GET", "/api/shipping/order/$order")).getJSONObject("shipment")
        assertEquals("1000000017", shipment.getString("docket"))
        assertTrue(shipment.getString("history").contains("Laptop"))

        assertEquals(409, post("/api/shipping/order/$order/undo", JSONObject().put("reason", "")).status)
        assertEquals(200, post("/api/shipping/order/$order/undo", JSONObject().put("reason", "wrong order")).status)
        assertTrue(obj(call("GET", "/api/shipping/order/$order")).isNull("shipment"))
        assertEquals(1, obj(call("GET", "/api/shipping/count")).getInt("count"))
    }

    @Test fun shippingByHandFromTheLaptopKeepsThePhotoAndWarnsOfTheNumber() {
        val r = call("POST", "/api/upload/ship", picture, mapOf("order" to "$order", "courier" to "DTDC", "tracking" to "D1"))
        assertEquals(200, r.status)
        assertEquals(1, obj(call("GET", "/api/shipping/order/$order")).getJSONObject("shipment").getJSONArray("photos").length())
        assertEquals(order, obj(call("GET", "/api/shipping/docket", query = mapOf("number" to "d1", "except" to "0"))).getLong("orderId"))
    }

    @Test fun theOrdersShipRouteRecordsHistory() {
        assertEquals(200, post("/api/orders/$order/ship", JSONObject().put("courier", "DTDC").put("tracking", "D2")).status)
        assertTrue(obj(call("GET", "/api/shipping/order/$order")).getJSONObject("shipment").getString("history").contains("by hand"))
    }

    @Test fun thePartInViewIsReadThroughTheLaptop() = runBlocking {
        val id = upload()
        val photo = obj(call("GET", "/api/shipping")).getJSONArray("pending").getJSONObject(0).getJSONArray("photos").getLong(0)
        val body = JSONObject().put("photo", photo).put("left", 0).put("top", 0).put("right", 1).put("bottom", 0.5)
        assertEquals(200, post("/api/shipping/parcel/$id/reread", body).status)
        assertEquals(400, post("/api/shipping/parcel/$id/reread", body.put("right", 0)).status)
    }

    @Test fun aLabelPhotoIsAddedToAShippedOrderThroughTheLaptop() = runBlocking {
        db.orderDao().update(db.orderDao().get(order)!!.copy(status = OrderStatus.DELIVERED, courier = "Shree Anjani Courier", trackingNumber = "1000000017"))
        val before = db.orderDao().get(order)
        val check = obj(call("POST", "/api/upload/label-check", picture, mapOf("order" to "$order")))
        assertTrue(check.isNull("blocker"))
        assertEquals(403, call("POST", "/api/upload/label-attach", picture, mapOf("order" to "$order"), header = false).status)
        assertEquals(200, call("POST", "/api/upload/label-attach", picture, mapOf("order" to "$order", "stamp" to check.getString("stamp"))).status)
        val s = obj(call("GET", "/api/shipping/order/$order")).getJSONObject("shipment")
        val photo = s.getJSONArray("removable").getLong(0)
        assertEquals(before, db.orderDao().get(order))
        assertEquals(200, post("/api/shipping/order/$order/remove-photo", JSONObject().put("photo", photo).put("reason", "wrong")).status)
        assertEquals(0, obj(call("GET", "/api/shipping/order/$order")).getJSONObject("shipment").getJSONArray("photos").length())
    }

    /** A download carries the logo only when asked, only on the ticked pictures, and the phone's file stays. */
    @Test fun laptopDownloadsCarryTheLogoOnlyWhenAsked() = runBlocking {
        val large = ByteArrayOutputStream()
            .also { Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.GRAY) }.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
        val path = "photos/${java.util.UUID.randomUUID()}.jpg"
        val file = photoStore.file(path).apply { parentFile?.mkdirs(); writeBytes(large) }
        db.sareePhotoDao().insert(SareePhoto(sareeId = saree, filePath = path, sortOrder = 0))
        db.orderItemDao().insert(OrderItem(orderId = order, sareeId = saree, unitPrice = 600, unitWholesalePrice = 500))
        fun entry(query: Map<String, String>): ByteArray {
            val r = call("GET", "/api/orders/$order/photos-zip", query = query)
            assertEquals(200, r.status)
            return java.util.zip.ZipInputStream(r.body.inputStream()).use { zip -> assertTrue(zip.nextEntry != null); zip.readBytes() }
        }
        assertArrayEquals(large, entry(emptyMap()))
        val on = LogoChoice(on = true)
        assertTrue(!entry(mapOf("logo" to on.toJson())).contentEquals(large))
        assertArrayEquals(large, entry(mapOf("logo" to on.copy(selected = setOf("another")).toJson())))
        assertArrayEquals(large, file.readBytes())

        call("POST", "/api/upload/ship", large, mapOf("order" to "$order", "courier" to "DTDC", "tracking" to "D9"))
        val photo = obj(call("GET", "/api/shipping/order/$order")).getJSONObject("shipment").getJSONArray("photos").getLong(0)
        val plain = call("GET", "/api/shipping/photo/$photo", query = mapOf("download" to "1")).body
        val marked = call("GET", "/api/shipping/photo/$photo", query = mapOf("download" to "1", "logo" to on.toJson())).body
        val size = android.graphics.BitmapFactory.decodeByteArray(marked, 0, marked.size)
        assertTrue(size.height > 800 && size.width == 600)
        assertArrayEquals(plain, call("GET", "/api/shipping/photo/$photo", query = mapOf("download" to "1")).body)
    }
}
