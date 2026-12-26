package com.saayu.collection.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.saayu.collection.domain.PayBlock
import com.saayu.collection.domain.PayState
import com.saayu.collection.domain.PayTotals
import com.saayu.collection.domain.SupplierPay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** One rule decides what a supplier may be paid; shipping with a customer balance has to be chosen. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34], application = android.app.Application::class)
class SupplierPayTest {
    private lateinit var db: AppDatabase
    private lateinit var orders: OrderService
    private lateinit var suppliers: WholesalerService
    private var supplier = 0L

    @Before fun setUp() = runBlocking {
        db = InMemoryDatabaseTest.newDb()
        orders = OrderService(db, CartStore(db.cartDao(), db.sareeDao()))
        suppliers = WholesalerService(db)
        supplier = db.wholesalerDao().insert(Wholesaler(name = "Demo Supplier"))
    }

    @After fun tearDown() = db.close()

    private suspend fun order(status: OrderStatus = OrderStatus.CONFIRMED, received: Int = 600, paidOut: Int = 0): Long {
        val saree = db.sareeDao().insert(Saree(wholesalerId = supplier, name = "Silk", wholesalePrice = 500, margin = 100))
        val customer = db.customerDao().insert(Customer(name = "Meera Example"))
        val id = db.orderDao().insert(
            SareeOrder(customerId = customer, sareeId = saree, sellingPrice = 600, wholesalePrice = 500, status = status, sentToWholesalerAt = 1L),
        )
        if (received > 0) db.paymentDao().insert(Payment(orderId = id, direction = PaymentDirection.IN, amount = received))
        if (paidOut > 0) db.paymentDao().insert(Payment(orderId = id, direction = PaymentDirection.OUT, amount = paidOut))
        return id
    }

    private suspend fun row(id: Long) = suppliers.ledger(supplier)!!.owing.single { it.order.id == id }
    private suspend fun rows() = db.paymentDao().getAll()
    private suspend fun list(value: String) = db.appTextDao().put(AppText(SupplierPay.LEGACY_KEY, value))

    @Test fun onlyAConfirmedOrderTheCustomerHasPaidForIsPayable() = runBlocking {
        val sent = order(OrderStatus.SENT_TO_WHOLESALER)
        val owing = order(received = 400)
        val good = order()
        assertEquals(PayState(500, 0, PayBlock.AWAITING_CONFIRMATION), row(sent).state)
        assertEquals(PayState(500, 0, PayBlock.AWAITING_CUSTOMER), row(owing).state)
        assertEquals(PayState(500, 500), row(good).state)
        val before = rows()
        assertTrue(orders.payWholesaler(sent, PayMethod.UPI, "") is OrderResult.Invalid)
        assertTrue(orders.payWholesaler(owing, PayMethod.UPI, "") is OrderResult.Invalid)
        assertNull(suppliers.markPaid(supplier, listOf(good, owing), PayMethod.UPI))
        assertEquals(before, rows())
        assertEquals(500, suppliers.markPaid(supplier, listOf(good), PayMethod.UPI))
    }

    @Test fun aRaisedPriceWaitsForTheDifference() = runBlocking {
        val id = order()
        db.orderDao().update(db.orderDao().get(id)!!.copy(sellingPrice = 700))
        assertEquals(PayBlock.AWAITING_CUSTOMER, row(id).state.block)
        db.paymentDao().insert(Payment(orderId = id, direction = PaymentDirection.IN, amount = 100))
        assertEquals(500, row(id).payable)
    }

    @Test fun onlyListedShippedOrdersArePayableAndNeverMoreThanListed() = runBlocking {
        val listed = order(OrderStatus.SHIPPED, received = 0)
        val later = order(OrderStatus.SHIPPED)
        list("$listed:300")
        assertEquals(PayState(500, 300), row(listed).state)
        assertEquals(PayState(500, 0, PayBlock.NEEDS_REVIEW), row(later).state)
        val t = suppliers.ledger(supplier)!!.totals
        assertEquals(PayTotals(owed = 1000, review = 700, payable = 300), t)
        assertEquals(t.owed, t.confirmation + t.customer + t.review + t.payable)
        assertEquals(300, suppliers.markPaid(supplier, listOf(listed), PayMethod.UPI))
    }

    @Test fun shippingWithABalanceNeedsTheExactAmountSeen() = runBlocking {
        val id = order(received = 400, paidOut = 500)
        val before = rows()
        assertTrue(orders.ship(id, "India Post", "EM1") is OrderResult.Invalid)
        assertTrue(orders.ship(id, "India Post", "EM1", dueSeen = 100) is OrderResult.Invalid)
        assertEquals(OrderStatus.CONFIRMED, db.orderDao().get(id)!!.status)
        assertEquals(OrderResult.Ok(), orders.ship(id, "India Post", "EM1", dueSeen = 200))
        assertEquals(before, rows())
    }
}
