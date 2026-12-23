package com.saayu.collection.web

import com.saayu.collection.data.AppDatabase
import com.saayu.collection.data.CustomerService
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CustomersApiTest {
    private lateinit var db: AppDatabase
    private lateinit var app: WebApp
    private var sareeId = 0L

    @Before fun setUp() = runBlocking {
        db = InMemoryDatabaseTest.newDb()
        app = WebApp({ null }, handlers = listOf(CustomersApi(CustomerService(db))))
        val w = db.wholesalerDao().insert(Wholesaler(name = "Mauli"))
        sareeId = db.sareeDao().insert(Saree(wholesalerId = w, name = "Silk", wholesalePrice = 500, margin = 100))
    }

    @After fun tearDown() = db.close()

    private fun call(method: String, path: String, body: String = ""): HttpResponse = runBlocking {
        val headers = mutableMapOf("host" to "192.168.1.5:8080")
        if (method != "GET") headers["x-saayu-web"] = "1"
        app.signedIn(HttpRequest(method, path, emptyMap(), headers, body.toByteArray(), "192.168.1.8"))
    }

    private fun obj(r: HttpResponse) = JSONObject(String(r.body))

    private fun create(name: String = "Asha Patil", mobile: String = "9876543210", address: String = "Main road"): Long {
        val r = call("POST", "/api/customers", """{"name":"$name","mobile":"$mobile","notes":"","address":{"label":"","address":"$address","city":"Pune","pincode":"411001"}}""")
        assertEquals(String(r.body), 200, r.status)
        return obj(r).getLong("id")
    }

    private fun order(customer: Long, status: OrderStatus = OrderStatus.PLACED, paid: Int = 0) = runBlocking {
        val id = db.orderDao().insert(SareeOrder(customerId = customer, sareeId = sareeId, sellingPrice = 600, wholesalePrice = 500, status = status))
        if (paid > 0) db.paymentDao().insert(Payment(orderId = id, direction = PaymentDirection.IN, amount = paid))
        id
    }

    @Test fun createGivesAFirstDefaultAddressAndCleansTheNumber() {
        val id = create(mobile = "+91 98765 43210")
        val d = obj(call("GET", "/api/customers/$id"))
        assertEquals("9876543210", d.getString("mobile"))
        val a = d.getJSONArray("addresses")
        assertEquals(1, a.length())
        assertEquals("Home", a.getJSONObject(0).getString("label"))
        assertTrue(a.getJSONObject(0).getBoolean("isDefault"))
        assertEquals("Asha Patil", a.getJSONObject(0).getString("receiverName"))
        assertTrue(a.getJSONObject(0).getString("text").contains("Pune"))
    }

    @Test fun nameIsRequiredAndNumbersAreNotShared() {
        assertEquals(400, call("POST", "/api/customers", """{"name":"  "}""").status)
        val first = create()
        val dup = call("POST", "/api/customers", """{"name":"Other","mobile":"098765 43210"}""")
        assertEquals(400, dup.status)
        assertTrue(obj(dup).getString("error").contains("Asha Patil"))
        // editing a customer to keep their own number is fine
        assertEquals(200, call("PUT", "/api/customers/$first", """{"name":"Asha P","mobile":"9876543210","notes":"Likes silk"}""").status)
        assertEquals("Likes silk", obj(call("GET", "/api/customers/$first")).getString("notes"))
        // two customers with no number are fine
        assertEquals(200, call("POST", "/api/customers", """{"name":"A"}""").status)
        assertEquals(200, call("POST", "/api/customers", """{"name":"B"}""").status)
    }

    @Test fun anOldSharedNumberCanStillBeKeptWhenEditing() {
        val a = create("Asha", "9000000009")
        val b = runBlocking { db.customerDao().insert(com.saayu.collection.data.Customer(name = "Old", mobile = "9000000009")) }
        assertEquals(200, call("PUT", "/api/customers/$b", """{"name":"Old","mobile":"9000000009","notes":"Notes"}""").status)
        // but a new customer cannot take it
        assertEquals(400, call("POST", "/api/customers", """{"name":"New","mobile":"9000000009"}""").status)
        assertEquals(200, call("GET", "/api/customers/$a").status)
    }

    @Test fun listShowsRepeatAndOwes() {
        val a = create("Asha", "9000000001")
        val b = create("Bina", "9000000002")
        order(a, paid = 600); order(a, paid = 600)
        order(b, paid = 100)
        order(b, OrderStatus.CANCELLED)
        val rows = obj(call("GET", "/api/customers")).getJSONArray("customers")
        val byName = (0 until rows.length()).associate { rows.getJSONObject(it).getString("name") to rows.getJSONObject(it) }
        assertTrue(byName.getValue("Asha").getBoolean("repeat"))
        assertFalse(byName.getValue("Asha").getBoolean("owes"))
        assertEquals(1, byName.getValue("Bina").getInt("orderCount"))
        assertTrue(byName.getValue("Bina").getBoolean("owes"))
        assertEquals(1, byName.getValue("Bina").getInt("addressCount"))
    }

    @Test fun detailListsOrdersNewestFirstAndSumsOnlyActiveOnes() {
        val c = create()
        order(c, paid = 600)
        order(c, OrderStatus.CANCELLED)
        val d = obj(call("GET", "/api/customers/$c"))
        assertEquals(1, d.getInt("orderCount"))
        assertEquals(600, d.getInt("spent"))
        assertEquals(2, d.getJSONArray("orders").length())
        assertEquals("Silk", d.getJSONArray("orders").getJSONObject(0).getString("sareeName"))
        assertEquals(404, call("GET", "/api/customers/999").status)
    }

    @Test fun addressesAddEditDefaultAndHide() {
        val c = create()
        val second = call("POST", "/api/customers/$c/addresses", """{"label":"Office","address":"Plot 4","city":"Nashik"}""")
        assertEquals(200, second.status)
        val sid = obj(second).getLong("id")
        var addrs = obj(call("GET", "/api/customers/$c")).getJSONArray("addresses")
        assertEquals(2, addrs.length())
        assertEquals("Home", addrs.getJSONObject(0).getString("label")) // default first
        assertEquals(400, call("POST", "/api/customers/$c/addresses", """{"label":"","address":"x"}""").status)
        assertEquals(400, call("POST", "/api/customers/$c/addresses", """{"label":"Shop"}""").status)
        // make the second one default
        assertEquals(200, call("POST", "/api/customers/$c/addresses/$sid/default").status)
        addrs = obj(call("GET", "/api/customers/$c")).getJSONArray("addresses")
        assertEquals("Office", addrs.getJSONObject(0).getString("label"))
        assertEquals(1, (0 until addrs.length()).count { addrs.getJSONObject(it).getBoolean("isDefault") })
        // edit keeps it default
        assertEquals(200, call("PUT", "/api/customers/$c/addresses/$sid", """{"label":"Office","address":"Plot 5","city":"Nashik"}""").status)
        assertEquals("Plot 5", obj(call("GET", "/api/customers/$c")).getJSONArray("addresses").getJSONObject(0).getString("address"))
        // hiding the default passes the default on
        assertEquals(200, call("DELETE", "/api/customers/$c/addresses/$sid").status)
        addrs = obj(call("GET", "/api/customers/$c")).getJSONArray("addresses")
        assertEquals(1, addrs.length())
        assertTrue(addrs.getJSONObject(0).getBoolean("isDefault"))
        // someone else's address is not reachable through this customer
        val other = create("Other", "9111111111")
        assertEquals(404, call("DELETE", "/api/customers/$other/addresses/$sid").status)
        assertEquals(404, call("POST", "/api/customers/$other/addresses/$sid/default").status)
    }

    @Test fun deleteIsRefusedWithLiveOrdersButCancelledOnesGoWithTheCustomer() {
        val c = create()
        val live = order(c)
        assertEquals(409, call("DELETE", "/api/customers/$c").status)
        assertEquals(200, call("GET", "/api/customers/$c").status)
        runBlocking { db.orderDao().update(db.orderDao().get(live)!!.copy(status = OrderStatus.CANCELLED)) }
        assertEquals(200, call("DELETE", "/api/customers/$c").status)
        assertEquals(404, call("GET", "/api/customers/$c").status)
        assertEquals(0, runBlocking { db.orderDao().getAll().size })
        assertEquals(404, call("DELETE", "/api/customers/$c").status)
    }

    @Test fun pastedCustomerDetailsAreRead() {
        val r = obj(call("POST", "/api/customer-parse", """{"text":"Name: Meena Joshi\nMobile: 9822012345\nAddress: Shivaji nagar\nTaluka: Haveli\nDistrict: Pune\nState: Maharashtra\nPin code: 411002"}"""))
        assertTrue(r.getBoolean("found"))
        assertEquals("Meena Joshi", r.getString("name"))
        assertEquals("9822012345", r.getString("mobile"))
        assertEquals("411002", r.getString("pincode"))
        val kept = obj(call("POST", "/api/customer-parse", """{"text":"Demo Customer\n9000000000\n1 Demo Road 411001, alt 8000000000","current":{"mobile":"9111111111"}}"""))
        assertEquals("9111111111", kept.getString("mobile"))
        assertEquals("Demo Customer", kept.getString("name"))
        assertEquals("1 Demo Road", kept.getString("address"))
        val offered = kept.getJSONArray("chips").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("field") + "=" + a.getJSONObject(it).getString("value") } }
        assertTrue(offered.toString(), offered.containsAll(listOf("mobile=9000000000", "mobile=8000000000", "add=8000000000")))
        assertFalse(obj(call("POST", "/api/customer-parse", """{"text":"hello"}""")).getBoolean("found"))
    }
}
