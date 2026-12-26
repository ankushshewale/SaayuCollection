package com.saayu.collection.web

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.data.AppDatabase
import com.saayu.collection.data.CartStore
import com.saayu.collection.data.Customer
import com.saayu.collection.data.CustomerAddress
import com.saayu.collection.data.InMemoryDatabaseTest
import com.saayu.collection.data.OrderService
import com.saayu.collection.data.PhotoStore
import com.saayu.collection.data.Saree
import com.saayu.collection.data.Wholesaler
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
class OrdersApiTest {
    private lateinit var db: AppDatabase
    private lateinit var app: WebApp
    private var w1 = 0L
    private var w2 = 0L
    private var s1 = 0L
    private var s2 = 0L
    private var other = 0L
    private var customer = 0L
    private var home = 0L
    private var office = 0L

    @Before fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = InMemoryDatabaseTest.newDb()
        val service = OrderService(db, CartStore(db.cartDao(), db.sareeDao())) { "9000000000" }
        app = WebApp({ null }, handlers = listOf(OrdersApi(service, PhotoStore(context)), ComposeApi(com.saayu.collection.data.ComposeService(db, service) { "9000000000" })))
        w1 = db.wholesalerDao().insert(Wholesaler(name = "Mauli", whatsappNumber = "9811111111", deliveryDays = 5))
        w2 = db.wholesalerDao().insert(Wholesaler(name = "Rani"))
        s1 = db.sareeDao().insert(Saree(wholesalerId = w1, name = "Silk", code = "S1", wholesalePrice = 500, margin = 100))
        s2 = db.sareeDao().insert(Saree(wholesalerId = w1, name = "Cotton", code = "C1", wholesalePrice = 300, margin = 100))
        other = db.sareeDao().insert(Saree(wholesalerId = w2, name = "Other", wholesalePrice = 200, margin = 50))
        customer = db.customerDao().insert(Customer(name = "Asha Patil", mobile = "9822000000"))
        home = db.addressDao().insert(CustomerAddress(customerId = customer, label = "Home", address = "Main road", city = "Pune", isDefault = true))
        office = db.addressDao().insert(CustomerAddress(customerId = customer, label = "Office", address = "Plot 4", city = "Nashik"))
    }

    @After fun tearDown() = db.close()

    private fun call(method: String, path: String, body: String = "", query: Map<String, String> = emptyMap()): HttpResponse = runBlocking {
        val headers = mutableMapOf("host" to "192.168.1.5:8080")
        if (method != "GET") headers["x-saayu-web"] = "1"
        app.signedIn(HttpRequest(method, path, query, headers, body.toByteArray(), "192.168.1.8"))
    }

    private fun obj(r: HttpResponse) = JSONObject(String(r.body))
    private fun add(saree: Long, color: String = "", qty: Int = 1, startNew: Boolean = false) =
        call("POST", "/api/cart/add", """{"sareeId":$saree,"color":"$color","quantity":$qty,"startNew":$startNew}""")

    private fun place(address: Long = home, confirmed: Boolean = true, lineAddress: String = "{}") =
        call("POST", "/api/checkout", """{"customerId":$customer,"addressId":$address,"paidConfirmed":$confirmed,"method":"UPI","lineAddress":$lineAddress}""")

    private fun placeOne(): Long {
        assertEquals(200, add(s1, "Red", 2).status)
        val r = place()
        assertEquals(String(r.body), 200, r.status)
        return obj(r).getJSONArray("ids").getLong(0)
    }

    /** A message as the laptop's composer writes it, the only way the page gets one. */
    private fun composed(kind: String, id: Long) = obj(call("POST", "/api/compose", """{"kind":"$kind","order":$id}"""))

    private fun post(id: Long, action: String, body: String = "{}") = call("POST", "/api/orders/$id/$action", body)

    @Test fun cartMergesQuantitiesEditsPricesAndKeepsOneWholesaler() {
        assertEquals(200, add(s1, "Red").status)
        assertEquals(200, add(s1, "Red", 2).status)
        assertEquals(200, add(s2, "Blue").status)
        var cart = obj(call("GET", "/api/cart"))
        assertEquals(2, cart.getJSONArray("lines").length())
        assertEquals("Mauli", cart.getString("wholesalerName"))
        assertEquals(3 * 600 + 400, cart.getInt("total"))
        // a second wholesaler is refused unless the cart is restarted
        val conflict = add(other)
        assertEquals(409, conflict.status)
        assertTrue(obj(conflict).getBoolean("otherWholesaler"))
        assertEquals(200, add(other, startNew = true).status)
        cart = obj(call("GET", "/api/cart"))
        assertEquals(1, cart.getJSONArray("lines").length())
        assertEquals("Rani", cart.getString("wholesalerName"))
        val line = cart.getJSONArray("lines").getJSONObject(0).getLong("id")
        assertEquals(200, call("PUT", "/api/cart/lines/$line", """{"quantity":500,"price":300}""").status)
        val edited = obj(call("GET", "/api/cart")).getJSONArray("lines").getJSONObject(0)
        assertEquals(99, edited.getInt("quantity")) // capped
        assertEquals(300, edited.getInt("unitPrice"))
        assertEquals(400, call("PUT", "/api/cart/lines/$line", """{"price":0}""").status)
        assertEquals(200, call("DELETE", "/api/cart/lines/$line").status)
        assertEquals(0, obj(call("GET", "/api/cart")).getJSONArray("lines").length())
        assertEquals(404, add(9999).status)
    }

    @Test fun checkoutChecksEverythingBeforePlacing() {
        assertEquals("Your cart is empty", obj(place()).getString("error"))
        add(s1, "Red")
        assertEquals("Confirm that you received the full payment", obj(place(confirmed = false)).getString("error"))
        assertEquals("Choose the delivery address", obj(place(address = 0)).getString("error"))
        assertEquals(400, call("POST", "/api/checkout", """{"customerId":999,"addressId":$home,"paidConfirmed":true}""").status)
        // nothing was placed and the cart is still full
        assertEquals(0, obj(call("GET", "/api/orders")).getJSONArray("orders").length())
        assertEquals(1, obj(call("GET", "/api/cart")).getJSONArray("lines").length())
        // the second press of the button (or the phone) finds an empty cart
        assertEquals(200, place().status)
        assertEquals(400, place().status)
        assertEquals(1, obj(call("GET", "/api/orders")).getJSONArray("orders").length())
    }

    @Test fun linesToDifferentAddressesBecomeSeparateOrders() {
        add(s1, "Red"); add(s2, "Blue")
        val lineId = obj(call("GET", "/api/cart")).getJSONArray("lines").getJSONObject(1).getLong("id")
        val r = obj(place(lineAddress = """{"$lineId":$office}"""))
        assertEquals(2, r.getJSONArray("ids").length())
        val orders = obj(call("GET", "/api/orders")).getJSONArray("orders")
        assertEquals(2, orders.length())
        // each is paid in full and ready to send
        for (i in 0 until 2) assertEquals("TO_SEND", orders.getJSONObject(i).getString("state"))
        assertEquals(0, obj(call("GET", "/api/cart")).getJSONArray("lines").length())
    }

    @Test fun orderGoesThroughEveryStep() {
        val id = placeOne()
        var d = obj(call("GET", "/api/orders/$id"))
        assertEquals("TO_SEND", d.getString("state"))
        assertEquals(1200, d.getInt("price"))
        assertEquals(1000, d.getInt("wholesalePrice"))
        assertEquals(1200, d.getInt("received"))
        val toSupplier = composed("wholesalerOrder", id)
        assertTrue(toSupplier.getString("text").contains("Silk"))
        assertTrue(toSupplier.getString("text").contains("Color: Red"))
        assertTrue(toSupplier.getString("text").contains("Qty: 2"))
        assertEquals("919811111111", toSupplier.getString("wa"))
        assertTrue(composed("orderDetails", id).getString("text").contains("Silk"))
        assertTrue(d.getBoolean("canSend"))
        // too early
        assertEquals(409, post(id, "delivered").status)
        assertEquals(409, post(id, "confirm").status)
        assertEquals(409, post(id, "ship", """{"courier":"DTDC","tracking":"X1"}""").status)
        assertEquals(409, post(id, "pay-wholesaler").status)
        // send
        assertEquals(200, post(id, "sent").status)
        assertEquals("SENT", obj(call("GET", "/api/orders/$id")).getString("state"))
        assertEquals(409, post(id, "sent").status)
        // the wholesaler raises its price; confirm with new prices
        val item = obj(call("GET", "/api/orders/$id")).getJSONArray("items").getJSONObject(0).getLong("id")
        assertEquals(400, post(id, "prices", """{"lines":[{"itemId":$item,"wholesale":0,"customer":null}],"confirm":true}""").status)
        assertEquals(200, post(id, "prices", """{"lines":[{"itemId":$item,"wholesale":550,"customer":null}],"changeCustomer":false,"confirm":true}""").status)
        d = obj(call("GET", "/api/orders/$id"))
        assertEquals("CONFIRMED", d.getString("state"))
        assertEquals(1100, d.getInt("wholesalePrice"))
        assertEquals(1200, d.getInt("price")) // the customer keeps her price
        assertEquals(1100, d.getInt("wholesalerDue"))
        // pay the wholesaler, then ship
        assertEquals(409, post(id, "ship", """{"courier":"DTDC","tracking":"X1"}""").status)
        assertEquals(200, post(id, "pay-wholesaler", """{"method":"UPI","note":"ref1"}""").status)
        assertEquals(409, post(id, "pay-wholesaler").status)
        assertEquals("READY_TO_SHIP", obj(call("GET", "/api/orders/$id")).getString("state"))
        assertEquals(400, post(id, "ship", """{"courier":"","tracking":"X1"}""").status)
        assertEquals(400, post(id, "ship", """{"courier":"DTDC","tracking":" "}""").status)
        assertEquals(200, post(id, "ship", """{"courier":"DTDC","tracking":"X1"}""").status)
        val shipped = composed("shipped", id).getString("text")
        assertTrue(shipped.contains("DTDC"))
        assertTrue(shipped.contains("X1"))
        d = obj(call("GET", "/api/orders/$id"))
        assertEquals("SHIPPED", d.getString("state"))
        assertFalse(d.isNull("expectedAt"))
        assertEquals("X1", d.getString("tracking"))
        assertFalse(d.getBoolean("canEditPrices"))
        assertEquals(409, post(id, "cancel").status)
        // deliver, report a problem, resolve it
        assertEquals(200, post(id, "delivered").status)
        assertEquals("DELIVERED", obj(call("GET", "/api/orders/$id")).getString("state"))
        assertEquals(400, post(id, "issue", """{"note":"  "}""").status)
        assertEquals(200, post(id, "issue", """{"note":"Torn border"}""").status)
        d = obj(call("GET", "/api/orders/$id"))
        assertEquals("ISSUE", d.getString("state"))
        assertTrue(composed("claim", id).getString("text").contains("Torn border"))
        assertEquals(200, post(id, "resolve").status)
        assertEquals("DELIVERED", obj(call("GET", "/api/orders/$id")).getString("state"))
    }

    @Test fun raisedPriceLeavesABalanceThatMustBePaidBeforeSending() {
        val id = placeOne()
        val item = obj(call("GET", "/api/orders/$id")).getJSONArray("items").getJSONObject(0).getLong("id")
        assertEquals(200, post(id, "prices", """{"lines":[{"itemId":$item,"wholesale":null,"customer":700}],"changeCustomer":true}""").status)
        var d = obj(call("GET", "/api/orders/$id"))
        assertEquals("BALANCE_DUE", d.getString("state"))
        assertEquals(200, d.getInt("remaining"))
        assertFalse(d.getBoolean("canSend"))
        assertEquals(409, post(id, "sent").status)
        assertTrue(composed("paymentReminder", id).getString("wa").isNotEmpty())
        assertEquals(400, post(id, "payment", """{"amount":0}""").status)
        assertEquals(400, post(id, "payment", """{"amount":500}""").status)
        assertEquals(200, post(id, "payment", """{"amount":200,"method":"CASH","note":"hand"}""").status)
        d = obj(call("GET", "/api/orders/$id"))
        assertEquals("TO_SEND", d.getString("state"))
        assertEquals(2, d.getJSONArray("payments").length())
        assertEquals(400, post(id, "payment", """{"amount":1}""").status)
    }

    @Test fun cancelAddressChangeAndMissingOrders() {
        val id = placeOne()
        assertEquals(200, post(id, "address", """{"addressId":$office}""").status)
        assertEquals("Office", obj(call("GET", "/api/orders/$id")).getJSONObject("delivery").getString("label"))
        assertEquals(400, post(id, "address", """{"addressId":9999}""").status)
        assertEquals(200, post(id, "cancel").status)
        val d = obj(call("GET", "/api/orders/$id"))
        assertEquals("CANCELLED", d.getString("state"))
        assertEquals(409, post(id, "address", """{"addressId":$home}""").status)
        assertEquals(409, post(id, "cancel").status)
        assertEquals(404, call("GET", "/api/orders/999").status)
        assertEquals(404, post(999, "sent").status)
        val row = obj(call("GET", "/api/orders")).getJSONArray("orders").getJSONObject(0)
        assertTrue(row.getBoolean("cancelled"))
        assertEquals("Asha Patil", row.getString("customerName"))
    }

    @Test fun photoZip() {
        val id = placeOne()
        val z = call("GET", "/api/orders/$id/photos-zip")
        assertEquals(200, z.status)
        assertEquals("application/zip", z.contentType)
    }

    /** The whole out-of-stock story as the laptop does it: split, advance, credit, refund and undo. */
    @Test fun outOfStockAdvanceCreditRefundAndUndo() {
        val id = placeOne()                                   // 2 x 600, cost 2 x 500, paid 1200
        assertEquals(200, post(id, "sent").status)
        assertEquals(200, post(id, "confirm").status)
        assertEquals(200, post(id, "pay-wholesaler").status)  // 1000
        val item = obj(call("GET", "/api/orders/$id")).getJSONArray("items").getJSONObject(0).getLong("id")

        val plan = obj(post(id, "split-plan", """{"units":{"$item":1}}""")).getJSONObject("plan")
        assertEquals(600, plan.getInt("removedSelling"))
        assertEquals(500, plan.getInt("removedCost"))
        val body = """{"units":{"$item":1},"reason":"Out of stock","snapshot":"${plan.getString("snapshot")}","customerMoney":null,"wholesalerMoney":null}"""
        assertEquals(200, post(id, "cancel-units", body).status)
        assertTrue(post(id, "cancel-units", body).status >= 400)  // a second click changes nothing

        var money = obj(call("GET", "/api/money", query = mapOf("wholesaler" to "0")))
        val part = money.getJSONArray("advances").getJSONObject(0).getLong("orderId")
        assertEquals(600, money.getJSONArray("advances").getJSONObject(0).getInt("paidIn"))
        assertEquals(500, money.getJSONArray("credits").getJSONObject(0).getInt("paidOut"))
        assertEquals(600, obj(call("GET", "/api/orders/$part")).getJSONObject("money").getInt("advance"))

        // Refund some of the advance, more than is held is refused, then undo is no longer possible.
        assertTrue(post(part, "refund", """{"side":"customer","amount":700,"expected":600,"method":"UPI"}""").status >= 400)
        assertEquals(200, post(part, "refund", """{"side":"customer","amount":100,"expected":600,"method":"UPI"}""").status)
        assertTrue(post(part, "undo").status >= 400)

        // The rest of the advance and the credit pay towards a new order.
        assertEquals(500, obj(call("GET", "/api/advance", query = mapOf("customer" to "$customer"))).getJSONArray("sources").getJSONObject(0).getInt("available"))
        assertEquals(200, add(s2, "Blue", 2).status)          // 2 x 400, cost 2 x 300
        val placed = call("POST", "/api/checkout",
            """{"customerId":$customer,"addressId":$home,"paidConfirmed":true,"method":"CASH","lineAddress":{},"advance":{"$home":{"$part":500}}}""")
        assertEquals(String(placed.body), 200, placed.status)
        val next = obj(placed).getJSONArray("ids").getLong(0)
        assertEquals(800, obj(call("GET", "/api/orders/$next")).getInt("received"))
        assertEquals(200, post(next, "sent").status)
        assertEquals(200, post(next, "confirm").status)
        assertEquals(200, post(next, "pay-wholesaler", """{"method":"UPI","credit":{"$part":500}}""").status)
        assertEquals(600, obj(call("GET", "/api/orders/$next")).getInt("paidOut"))

        money = obj(call("GET", "/api/money", query = mapOf("wholesaler" to "0")))
        assertEquals(0, money.getJSONArray("advances").length())
        assertEquals(0, money.getJSONArray("credits").length())
        assertEquals(200, post(part, "archive").status)
    }

    /** Money screens only know order numbers; this is where their saree pictures come from. */
    @Test fun picturesForOrders() {
        val id = placeOne()
        val found = obj(call("GET", "/api/pics", query = mapOf("orders" to "$id,999,abc"))).getJSONObject("orders")
        val line = found.getJSONArray(id.toString()).getJSONObject(0)
        assertEquals("Silk", line.getString("name"))
        assertEquals("Red", line.getString("color"))
        assertEquals(2, line.getInt("quantity"))
        assertTrue(line.isNull("photo"))
        assertFalse(line.getBoolean("mainOnly"))
        assertEquals(0, found.getJSONArray("999").length())
        assertFalse(found.has("abc"))
    }

    @Test fun theCartOfAnArchivedWholesalerIsMarkedAndCannotBeOrdered() {
        assertEquals(200, add(s1).status)
        runBlocking { db.wholesalerDao().update(db.wholesalerDao().get(w1)!!.copy(isArchived = true)) }
        assertTrue(obj(call("GET", "/api/cart")).getBoolean("archived"))
        assertEquals(400, place().status)
        val more = add(s2)
        assertEquals(400, more.status)
        assertEquals("This supplier is archived", obj(more).getString("error"))
        assertEquals(400, add(s2, startNew = true).status)
        assertEquals(1, obj(call("GET", "/api/cart")).getJSONArray("lines").length())
    }
}
