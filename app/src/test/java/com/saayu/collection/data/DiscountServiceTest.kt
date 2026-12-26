package com.saayu.collection.data

import com.saayu.collection.domain.DiscountInput
import com.saayu.collection.domain.Discounts
import com.saayu.collection.domain.Money
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A discount on a whole order, and the money it leaves to refund, keep or put back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DiscountServiceTest {
    private lateinit var db: AppDatabase
    private lateinit var service: OrderService
    private val money get() = service.money
    private var asha = 0L
    private var address = 0L
    private var paithani = 0L
    private var jari = 0L

    @Before fun setUp() = runBlocking {
        db = InMemoryDatabaseTest.newDb()
        service = OrderService(db, CartStore(db.cartDao(), db.sareeDao()))
        val w = db.wholesalerDao().insert(Wholesaler(name = "A"))
        asha = db.customerDao().insert(Customer(name = "Asha Demo"))
        address = db.addressDao().insert(CustomerAddress(customerId = asha, address = "Lane", isDefault = true))
        paithani = db.sareeDao().insert(Saree(wholesalerId = w, name = "Paithani", wholesalePrice = 1000, margin = 200))
        jari = db.sareeDao().insert(Saree(wholesalerId = w, name = "Jari", wholesalePrice = 750, margin = 150))
    }

    @After fun tearDown() = db.close()

    /** 1 x Paithani (1200 / 1000) + 3 x Jari (900 / 750) = 3900, cost 3250. */
    private suspend fun place(discount: DiscountInput? = null): OrderResult {
        service.addToCart(paithani, "", 1, startNew = false)
        service.addToCart(jari, "", 3, startNew = false)
        return service.place(PlaceRequest(asha, address, paidConfirmed = true, discount = discount?.let { mapOf(address to it) }.orEmpty()))
    }

    private suspend fun order(discount: DiscountInput? = null) = (place(discount) as OrderResult.Ok).ids.single()
    private suspend fun o(id: Long) = db.orderDao().get(id)!!
    private suspend fun lines(id: Long) = db.orderItemDao().getForOrder(id)
    private suspend fun held(id: Long) = service.full(id)!!.held
    private suspend fun cashIn() = Money.cash(db.paymentDao().getAll(), PaymentDirection.IN)
    private suspend fun discountTo(id: Long, rupees: Int, reapply: Int = 0, expected: Int? = null) =
        service.editPrices(id, emptyList(), false, false, DiscountInput(rupees), reapply, expected)

    @Test fun sharesAlwaysAddUpToTheDiscount() {
        assertEquals(listOf(34, 33, 33), Discounts.shares(listOf(100, 100, 100), 100))
        for (d in listOf(1, 7, 149, 150, 3899)) assertEquals(d, Discounts.shares(listOf(1200, 2700), d).sum())
        // The last unit of a line carries the odd rupee.
        assertEquals(33, Discounts.moved(100, 3, 1))
        assertEquals(100, Discounts.moved(100, 3, 3))
    }

    @Test fun anOrderIsChargedItsTotalLessTheDiscountAndPricesStay() = runBlocking {
        val id = order(DiscountInput(150))
        assertEquals(3750, o(id).sellingPrice)
        assertEquals(3250, o(id).wholesalePrice)
        assertEquals(150, lines(id).sumOf { it.discount })
        assertEquals(3900, lines(id).sumOf { it.unitPrice * it.quantity })
        assertEquals(3750, db.paymentDao().totalReceived(id))
    }

    @Test fun aPercentIsKeptInWholeRupees() = runBlocking {
        val id = order(DiscountInput(0, percent = 7))
        assertEquals(273, lines(id).sumOf { it.discount })
        assertEquals(7, o(id).discountPercent)
    }

    @Test fun sellingBelowCostNeedsToBeConfirmedAndNothingIsSavedWithout() = runBlocking {
        assertTrue(place(DiscountInput(700)) is OrderResult.Invalid)
        assertTrue(db.orderDao().getAll().isEmpty())
        service.clearCart()
        assertTrue(place(DiscountInput(3900, belowCostOk = true)) is OrderResult.Invalid)
        service.clearCart()
        assertEquals(3200, o(order(DiscountInput(700, belowCostOk = true))).sellingPrice)
    }

    @Test fun keptExcessIsHeldWithoutMovingMoney() = runBlocking {
        val id = order()
        assertEquals(OrderResult.Ok(), discountTo(id, 150))
        assertEquals(150, service.orderMoney(id).overpaid)
        assertEquals(OrderResult.Ok(), money.keep(id, 150, 150))
        assertEquals(150, held(id))
        assertEquals(0, service.orderMoney(id).overpaid)
        assertEquals(3900, cashIn())
        assertEquals(150, money.toSettle().advanceTotal)
        // A second tap with the same figure changes nothing.
        assertTrue(money.keep(id, 150, 150) is OrderResult.Invalid)
        assertEquals(150, held(id))
    }

    @Test fun heldMoneyCanBeRefundedUsedOrPutBackButNeverTwice() = runBlocking {
        val id = order()
        discountTo(id, 150)
        money.keep(id, 150, 150)
        // Raising the price does not touch held money without agreement.
        assertEquals(OrderResult.Ok(), discountTo(id, 50, expected = 150))
        assertEquals(150, held(id))
        assertEquals(100, o(id).sellingPrice - money.applied(id))
        // Back to 150 off, then up again with agreement.
        discountTo(id, 150)
        assertEquals(OrderResult.Ok(), discountTo(id, 50, reapply = 100, expected = 150))
        assertEquals(50, held(id))
        assertEquals(o(id).sellingPrice, money.applied(id))
        assertEquals(1, db.paymentDao().forOrder(id).size)
        assertEquals(OrderResult.Ok(), money.refundAdvance(id, 50, 50, PayMethod.UPI))
        assertEquals(0, held(id))
        assertEquals(3850, cashIn())
        assertEquals(o(id).sellingPrice, money.applied(id))
    }

    @Test fun heldMoneyPaysTowardsAnotherOrderOnce() = runBlocking {
        val id = order()
        discountTo(id, 150)
        money.keep(id, 150, 150)
        service.addToCart(jari, "", 1, startNew = false)
        val next = (service.place(PlaceRequest(asha, address, paidConfirmed = true, advance = mapOf(address to mapOf(id to 150)))) as OrderResult.Ok).ids.single()
        assertEquals(0, held(id))
        assertEquals(900, money.applied(next))
        assertEquals(o(id).sellingPrice, money.applied(id))
        assertEquals(3750 + 900, cashIn())
    }

    @Test fun cancellingPartTakesItsShareOfTheDiscountAndUndoPutsItBack() = runBlocking {
        val id = order(DiscountInput(150))
        val before = lines(id).associate { it.sareeId to it.discount }
        val jariLine = lines(id).first { it.sareeId == jari }.id
        val chosen = mapOf(jariLine to 1)
        val part = (money.cancelUnits(CancelUnits(id, chosen, Money.OUT_OF_STOCK, money.plan(id, chosen)!!.snapshot, null, null)) as OrderResult.Ok).ids.single()
        assertEquals(150, lines(id).sumOf { it.discount } + lines(part).sumOf { it.discount })
        assertEquals(3750, o(id).sellingPrice + o(part).sellingPrice)
        assertTrue(money.undo(part) is OrderResult.Ok)
        assertEquals(before, lines(id).associate { it.sareeId to it.discount })
        assertEquals(3750, o(id).sellingPrice)
        assertNotNull(service.full(id))
        assertNull(o(id).cancelledAt)
    }
}
