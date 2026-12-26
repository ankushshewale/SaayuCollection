package com.saayu.collection.data

import com.saayu.collection.domain.HomePeriod
import com.saayu.collection.domain.HomeStats
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.OrderState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** An advance now and the balance later: what each step waits for, and where unpaid money is never counted. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PartPaymentTest {
    private lateinit var db: AppDatabase
    private lateinit var service: OrderService
    private var asha = 0L
    private var address = 0L
    private var paithani = 0L

    @Before fun setUp() = runBlocking {
        db = InMemoryDatabaseTest.newDb()
        service = OrderService(db, CartStore(db.cartDao(), db.sareeDao()))
        val w = db.wholesalerDao().insert(Wholesaler(name = "A"))
        asha = db.customerDao().insert(Customer(name = "Asha Demo"))
        address = db.addressDao().insert(CustomerAddress(customerId = asha, address = "Lane", isDefault = true))
        paithani = db.sareeDao().insert(Saree(wholesalerId = w, name = "Paithani", wholesalePrice = 1000, margin = 200))
    }

    @After fun tearDown() = db.close()

    /** 2 x Paithani = 2400, cost 2000. */
    private suspend fun place(cash: Int?, confirmed: Boolean = true): OrderResult {
        service.addToCart(paithani, "", 2, startNew = false)
        return service.place(PlaceRequest(asha, address, paidConfirmed = confirmed, partCash = cash?.let { mapOf(address to it) }))
    }

    private suspend fun full(id: Long) = service.full(id)!!
    private suspend fun home() = HomeStats.compute(
        db.orderDao().getAll(), db.orderItemDao().getAll(), db.paymentDao().getAll(), db.sareeDao().getAll(0).associate { it.id to it.wholesalerId },
        0, HomePeriod.MONTH, System.currentTimeMillis(),
    )

    @Test fun theAdvanceMustBeAboveNothingAndBelowTheTotal() = runBlocking {
        for (cash in listOf(0, 2400, 2500, -1)) {
            assertTrue("$cash", place(cash) is OrderResult.Invalid)
            service.clearCart()
        }
        assertTrue(place(500, confirmed = false) is OrderResult.Invalid)
        assertTrue(db.orderDao().getAll().isEmpty())
        assertTrue(db.paymentDao().getAll().isEmpty())
    }

    @Test fun theOrderGoesOutOnTheAdvanceButTheSupplierIsPaidOnlyAfterTheBalance() = runBlocking {
        val id = (place(900) as OrderResult.Ok).ids.single()
        assertEquals(PaymentMode.PART, full(id).order.paymentMode)
        assertEquals(900, full(id).order.advanceRequired)
        assertEquals(OrderState.TO_SEND, full(id).state)
        assertEquals(OrderResult.Ok(), service.markSent(id))
        assertEquals(OrderResult.Ok(), service.confirm(id))
        assertTrue(service.payWholesaler(id, PayMethod.UPI, "") is OrderResult.Invalid)
        assertEquals(0, db.paymentDao().totalPaidOut(id))
        assertEquals(900, home().received)
        assertEquals(1500, home().toReceive)
        // A second tap with the balance that was on screen records nothing.
        assertEquals(OrderResult.Ok(), service.recordPayment(id, 500, PayMethod.UPI, "", expected = 1500))
        assertTrue(service.recordPayment(id, 500, PayMethod.UPI, "", expected = 1500) is OrderResult.Invalid)
        assertEquals(OrderResult.Ok(), service.recordPayment(id, 1000, PayMethod.CASH, "", expected = 1000))
        assertEquals(OrderResult.Ok(), service.payWholesaler(id, PayMethod.UPI, ""))
        assertEquals(0, home().toReceive)
    }

    @Test fun aFullAdvanceOrderIsUnchanged() = runBlocking {
        val id = (place(null) as OrderResult.Ok).ids.single()
        assertEquals(PaymentMode.FULL, full(id).order.paymentMode)
        assertEquals(2400, full(id).received)
        assertEquals(2400, OrderRules.requiredNow(full(id).order))
    }

    @Test fun deliveredProfitCountsOnceTheOrderIsPaidFor() = runBlocking {
        val id = (place(900) as OrderResult.Ok).ids.single()
        db.orderDao().update(full(id).order.copy(status = OrderStatus.DELIVERED, deliveredAt = System.currentTimeMillis()))
        home().let { assertEquals(0, it.deliveredProfit); assertEquals(400, it.unpaidProfit); assertEquals(1, it.unpaidOrders) }
        service.recordPayment(id, 1500, PayMethod.UPI, "")
        home().let { assertEquals(400, it.deliveredProfit); assertEquals(0, it.unpaidOrders) }
    }

    @Test fun theReminderSaysHowFarTheOrderHasGot() = runBlocking {
        val id = (place(900) as OrderResult.Ok).ids.single()
        suspend fun words() = service.paymentReminder(full(id))
        assertTrue(words().contains("Please pay the balance so that I can process your order further."))
        service.markSent(id)
        assertTrue(words().contains("Your order is placed. Please pay the balance so that I can process it further."))
        db.orderDao().update(full(id).order.copy(status = OrderStatus.SHIPPED))
        assertTrue(words().contains("Your parcel has been sent. Please pay the balance."))
        assertTrue(!words().contains("supplier", ignoreCase = true))
    }
}
