package com.saayu.collection.data

import com.saayu.collection.domain.HomePeriod
import com.saayu.collection.domain.Money
import com.saayu.collection.ui.orders.OrderFilter
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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

/** Cancelling, splitting, using and refunding money, against a real database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MoneyServiceTest {
    private lateinit var db: AppDatabase
    private lateinit var service: OrderService
    private lateinit var wholesalers: WholesalerService
    private lateinit var customers: CustomerService
    private val money get() = service.money
    private var w = 0L
    private var otherW = 0L
    private var asha = 0L
    private var address = 0L
    private var paithani = 0L
    private var jari = 0L
    private var foreign = 0L

    @Before fun setUp() = runBlocking {
        db = InMemoryDatabaseTest.newDb()
        service = OrderService(db, CartStore(db.cartDao(), db.sareeDao()))
        wholesalers = WholesalerService(db)
        customers = CustomerService(db)
        w = db.wholesalerDao().insert(Wholesaler(name = "A"))
        otherW = db.wholesalerDao().insert(Wholesaler(name = "B"))
        asha = db.customerDao().insert(Customer(name = "Asha Demo"))
        address = db.addressDao().insert(CustomerAddress(customerId = asha, address = "Lane", isDefault = true))
        paithani = saree(w, "Paithani", 1000, 200)
        jari = saree(w, "Jari", 750, 150)
        foreign = saree(otherW, "Silk", 1300, 200)
    }

    @After fun tearDown() = db.close()

    private suspend fun saree(wholesaler: Long, name: String, price: Int, margin: Int) =
        db.sareeDao().insert(Saree(wholesalerId = wholesaler, name = name, wholesalePrice = price, margin = margin))

    private suspend fun place(vararg lines: Pair<Long, Int>, advance: Map<Long, Int> = emptyMap(), confirmed: Boolean = true): OrderResult {
        lines.forEach { (s, q) -> service.addToCart(s, "", q, startNew = false) }
        return service.place(PlaceRequest(asha, address, paidConfirmed = confirmed, advance = if (advance.isEmpty()) emptyMap() else mapOf(address to advance)))
    }

    private suspend fun order(vararg lines: Pair<Long, Int>): Long = (place(*lines) as OrderResult.Ok).ids.single()
    private suspend fun o(id: Long) = db.orderDao().get(id)!!
    private suspend fun lines(id: Long) = db.orderItemDao().getForOrder(id)
    private suspend fun received(id: Long) = db.paymentDao().totalReceived(id)
    private suspend fun paidOut(id: Long) = db.paymentDao().totalPaidOut(id)

    private suspend fun sendAndPay(id: Long) {
        service.markSent(id); service.confirm(id)
        assertEquals(OrderResult.Ok(), service.payWholesaler(id, PayMethod.UPI, ""))
    }

    /** 1 x Paithani (1200 / 1000) + 3 x Jari (900 / 750) = 3900 / 3250, paid both sides. */
    private suspend fun paidOrder(): Long = order(paithani to 1, jari to 3).also { sendAndPay(it) }

    private suspend fun jariLine(id: Long) = lines(id).first { it.sareeId == jari }.id

    private suspend fun split(id: Long, units: Int = 1, customer: Int? = null, wholesaler: Int? = null): OrderResult {
        val chosen = mapOf(jariLine(id) to units)
        return money.cancelUnits(CancelUnits(id, chosen, Money.OUT_OF_STOCK, money.plan(id, chosen)!!.snapshot, customer, wholesaler))
    }

    private suspend fun part(id: Long, units: Int = 1) = (split(id, units) as OrderResult.Ok).ids.single()

    private suspend fun cash() = db.paymentDao().getAll().let { Money.cash(it, PaymentDirection.IN) to Money.cash(it, PaymentDirection.OUT) }

    @Test fun cancellingAWholeOrderHoldsBothSidesSeparately() = runBlocking {
        val id = paidOrder()
        assertEquals(OrderResult.Ok(), service.cancel(id, Money.OUT_OF_STOCK))
        assertEquals(Money.OUT_OF_STOCK, o(id).cancelReason)
        assertNotNull(o(id).cancelledAt)
        val m = money.toSettle()
        assertEquals(3900, m.advanceTotal)
        assertEquals(3250, m.creditTotal)
        assertEquals(0, money.toSettle(otherW).advanceTotal)
        assertEquals(3900, money.toSettle(w).advanceTotal)
    }

    @Test fun reusedMoneyShowsTheReplacementOnBothOrdersButASplitDoesNot() = runBlocking {
        val id = paidOrder()
        val cancelled = part(id)
        assertTrue(service.orderMoney(cancelled).replaces.isEmpty())
        assertTrue(service.orderMoney(cancelled).replacedBy.isEmpty())
        assertTrue(service.orderMoney(id).replaces.isEmpty())
        val next = (place(jari to 1, advance = mapOf(cancelled to 900)) as OrderResult.Ok).ids.single()
        assertEquals(listOf(Money.Reuse(cancelled, 900, 0)), service.orderMoney(next).replaces)
        assertEquals(listOf(Money.Reuse(next, 900, 0)), service.orderMoney(cancelled).replacedBy)
    }

    @Test fun theConfirmationShowsWhatTheOrderThenDoesAndNothingMovesBeforeIt() = runBlocking {
        val id = paidOrder()
        service.cancel(id, Money.OUT_OF_STOCK)
        val available = money.advanceSources(asha).associate { it.orderId to it.available }
        val use = Money.advanceUse(900, available, listOf(mapOf(id to 600)))
        assertEquals(Money.AdvanceUse(mapOf(id to 600), 600, 300, 3300), use)
        // Looking at it moves nothing.
        assertEquals(3900, money.toSettle().advanceTotal)
        val next = (place(jari to 1, advance = mapOf(id to 600)) as OrderResult.Ok).ids.single()
        assertEquals(use.left, money.toSettle().advanceTotal)
        assertEquals(use.cash, Money.cash(db.paymentDao().getAll().filter { it.orderId == next }, PaymentDirection.IN))
        assertEquals(listOf(Money.Reuse(id, 600, 0)), service.orderMoney(next).replaces)
        // No advance chosen: nothing to confirm, and the held money is untouched.
        assertEquals(0, Money.advanceUse(900, available, listOf(emptyMap())).used)
        place(jari to 1)
        assertEquals(use.left, money.toSettle().advanceTotal)
    }

    @Test fun aRefundFromTheCustomerPageComesOutOfTheNamedOrderOnly() = runBlocking {
        val first = paidOrder()
        service.cancel(first, Money.OUT_OF_STOCK)
        val second = order(paithani to 1)
        service.cancel(second, Money.CUSTOMER_CANCELLED)
        assertEquals(OrderResult.Ok(), money.refundAdvance(second, 500, 1200, PayMethod.UPI))
        assertEquals(mapOf(first to 3900, second to 700), money.advanceSources(asha).associate { it.orderId to it.available })
        // A page showing an old figure is refused.
        assertTrue(money.refundAdvance(second, 500, 1200, PayMethod.UPI) is OrderResult.Invalid)
    }

    /** The Money pending tab's rows for a wholesaler (0 for all) must be Home's Money to settle, order for order. */
    private suspend fun pendingTab(wholesalerId: Long = 0): Map<Long, Pair<Int, Int>> {
        val rows = service.list().filter {
            (wholesalerId == 0L || it.wholesalerId == wholesalerId) &&
                OrderFilter.MONEY_PENDING.shows(it.order, it.state, it.advance > 0 || it.credit > 0)
        }
        val home = money.toSettle(wholesalerId)
        assertEquals((home.advances + home.credits).map { it.order.id }.toSet(), rows.map { it.order.id }.toSet())
        assertEquals(home.advanceTotal, rows.sumOf { it.advance })
        assertEquals(home.creditTotal, rows.sumOf { it.credit })
        return rows.associate { it.order.id to (it.advance to it.credit) }
    }

    @Test fun anArchivedOrderStaysInMoneyPendingUntilBothBalancesAreZero() = runBlocking {
        val id = paidOrder()
        service.cancel(id, Money.OUT_OF_STOCK)
        val other = order(foreign to 1).also { sendAndPay(it) }
        service.cancel(other, Money.OUT_OF_STOCK)
        // Archived before its money was reviewed, as only an order cancelled by an older version can be.
        db.orderDao().update(o(id).copy(archivedAt = 1L, moneyReviewedAt = null, cancelReason = "", cancelledAt = null))
        assertEquals(setOf(other), pendingTab().keys)
        assertEquals(listOf(id), money.toSettle().toReview.map { it.id })

        assertEquals(OrderResult.Ok(), money.review(id, ReviewAnswer.Held, ReviewAnswer.Held))
        assertEquals(3900 to 3250, pendingTab().getValue(id))
        assertEquals(setOf(id), pendingTab(w).keys)
        assertEquals(setOf(other), pendingTab(otherW).keys)

        // Part used on a new order, then part refunded on each side.
        place(jari to 1, advance = mapOf(id to 900))
        assertEquals(3000 to 3250, pendingTab().getValue(id))
        assertEquals(OrderResult.Ok(), money.refundAdvance(id, 1000, 3000, PayMethod.UPI))
        assertEquals(OrderResult.Ok(), money.refundCredit(id, 250, 3250, PayMethod.UPI))
        assertEquals(2000 to 3000, pendingTab().getValue(id))

        // One side settled is not enough.
        assertEquals(OrderResult.Ok(), money.refundAdvance(id, 2000, 2000, PayMethod.UPI))
        assertEquals(0 to 3000, pendingTab().getValue(id))
        assertEquals(OrderResult.Ok(), money.refundCredit(id, 3000, 3000, PayMethod.UPI))
        assertEquals(setOf(other), pendingTab().keys)
        assertEquals(1L, o(id).archivedAt)
    }

    @Test fun anOrderRowShowsTheOrderedColorOrSaysItIsTheMainPhoto() = runBlocking {
        db.sareePhotoDao().insert(SareePhoto(sareeId = jari, filePath = "photos/main.jpg"))
        db.sareeColorDao().insert(SareeColor(sareeId = jari, colorName = "Red", photoPath = "photos/red.jpg")); db.sareeColorDao().insert(SareeColor(sareeId = jari, colorName = "Blue"))
        suspend fun row(color: String): OrderListRow {
            service.addToCart(jari, color, 1, startNew = false)
            val id = (service.place(PlaceRequest(asha, address, paidConfirmed = true)) as OrderResult.Ok).ids.single()
            return service.list().first { it.order.id == id }
        }
        val red = row("Red")
        val blue = row("Blue")
        assertEquals("photos/red.jpg" to false, red.cover to red.mainOnly)
        assertEquals("photos/main.jpg" to true, blue.cover to blue.mainOnly)
        // The customer's order history shows the same picture and says the same thing.
        val history = customers.full(asha)!!.orders.associateBy { it.order.id }
        for (r in listOf(red, blue)) assertEquals(r.cover to r.mainOnly, history.getValue(r.order.id).let { it.cover to it.mainOnly })
    }

    @Test fun moneyStillHeldIsNamedWhenDeletingOrArchiving() = runBlocking {
        val id = paidOrder()
        service.cancel(id, Money.OUT_OF_STOCK)
        assertEquals("Settle ₹3,900 advance and ₹3,250 credit first", service.orderMoney(id).archiveBlocker)
        assertEquals("Asha Demo has ₹3,900 advance on order #$id. Use it or refund it first.", customers.keptReason(asha))
        assertEquals(3900, customers.list().single().advance)
        assertEquals(3900, service.list().single().advance)
        assertEquals(3250, service.list().single().credit)
    }

    @Test fun oneUnitLeavesTheRestAsItWasAndMovesExactlyItsMoney() = runBlocking {
        val id = paidOrder()
        val before = o(id)
        val cashBefore = cash()
        val p = part(id)
        assertEquals(OrderStatus.CONFIRMED, o(id).status)
        assertEquals(before.orderedAt, o(id).orderedAt)
        assertEquals(3000, o(id).sellingPrice)
        assertEquals(2500, o(id).wholesalePrice)
        assertEquals(before.sellingPrice, o(id).sellingPrice + o(p).sellingPrice)
        assertEquals(before.wholesalePrice, o(id).wholesalePrice + o(p).wholesalePrice)
        assertEquals(2, lines(id).first { it.sareeId == jari }.quantity)
        assertEquals(1, lines(p).single().quantity)
        assertEquals(id, o(p).splitFromOrderId)
        assertEquals(3000 to 2500, received(id) to paidOut(id))
        assertEquals(900 to 750, received(p) to paidOut(p))
        assertEquals(cashBefore, cash())
        assertEquals(900, money.toSettle().advanceTotal)
        assertEquals(750, money.toSettle().creditTotal)
    }

    @Test fun removingTheFirstLineMovesTheOrderToTheNextOne() = runBlocking {
        val id = paidOrder()
        val first = lines(id).first { it.sareeId == paithani }.id
        val chosen = mapOf(first to 1)
        money.cancelUnits(CancelUnits(id, chosen, Money.OUT_OF_STOCK, money.plan(id, chosen)!!.snapshot))
        assertEquals(jari, o(id).sareeId)
        assertEquals(2700, o(id).sellingPrice)
    }

    @Test fun choosingEverythingIsAnOrdinaryCancellation() = runBlocking {
        val id = paidOrder()
        val chosen = lines(id).associate { it.id to it.quantity }
        val r = money.cancelUnits(CancelUnits(id, chosen, Money.OUT_OF_STOCK, money.plan(id, chosen)!!.snapshot))
        assertEquals(OrderResult.Ok(listOf(id)), r)
        assertEquals(OrderStatus.CANCELLED, o(id).status)
        assertEquals(1, db.orderDao().getAll().size)
    }

    @Test fun anUnpaidOrderMovesNothingAndAPartPaidOneNeedsATypedAmount() = runBlocking {
        val id = order(jari to 3)
        db.openHelper.writableDatabase.execSQL("DELETE FROM payment")
        val p = part(id)
        assertEquals(0, received(id) + received(p))

        db.paymentDao().insert(Payment(orderId = id, direction = PaymentDirection.IN, amount = 1500))
        val chosen = mapOf(lines(id).single().id to 1)
        val plan = money.plan(id, chosen)!!
        // 1800 is left on the order and 1500 was paid, so at least 600 of it belongs to the unit taken out.
        assertEquals(600, plan.customer.min)
        assertEquals(900, plan.customer.max)
        assertTrue(money.cancelUnits(CancelUnits(id, chosen, Money.OUT_OF_STOCK, plan.snapshot)) is OrderResult.Invalid)
        assertTrue(money.cancelUnits(CancelUnits(id, chosen, Money.OUT_OF_STOCK, plan.snapshot, customerMoney = 901)) is OrderResult.Invalid)
        assertTrue(money.cancelUnits(CancelUnits(id, chosen, Money.OUT_OF_STOCK, plan.snapshot, customerMoney = 599)) is OrderResult.Invalid)
        assertEquals("nothing was written", 2, db.orderDao().getAll().size)
        val r = money.cancelUnits(CancelUnits(id, chosen, Money.OUT_OF_STOCK, plan.snapshot, customerMoney = 700)) as OrderResult.Ok
        assertEquals(700, received(r.ids.single()))
        assertEquals(800, received(id))
    }

    @Test fun aStaleSheetAndADoubleTapDoNothing() = runBlocking {
        val id = paidOrder()
        val chosen = mapOf(jariLine(id) to 1)
        val request = CancelUnits(id, chosen, Money.OUT_OF_STOCK, money.plan(id, chosen)!!.snapshot)
        val results = coroutineScope { listOf(async { money.cancelUnits(request) }, async { money.cancelUnits(request) }).awaitAll() }
        assertEquals(1, results.count { it is OrderResult.Ok })
        assertEquals(2, db.orderDao().getAll().size)
        assertEquals(900, money.toSettle().advanceTotal)
    }

    @Test fun shippedOrdersAndOpenIssuesCannotBeSplit() = runBlocking {
        val id = paidOrder()
        val chosen = mapOf(jariLine(id) to 1)
        service.reportIssue(id, "torn")
        assertNull(money.plan(id, chosen))
        service.resolveIssue(id)
        service.ship(id, "India Post", "X1")
        assertNull(money.plan(id, chosen))
        assertTrue(service.cancel(id) is OrderResult.Invalid)
    }

    @Test fun advanceAndCreditAreUsedOnlyWhenChosenAndOnlyWithinTheBalance() = runBlocking {
        val old = paidOrder()
        service.cancel(old, Money.OUT_OF_STOCK)
        val cashBefore = cash()
        // Not chosen: the full amount is cash and the balance is untouched.
        val plain = order(foreign to 1)
        assertEquals(3900, money.toSettle().advanceTotal)
        assertEquals(cashBefore.first + 1500, cash().first)

        assertTrue(place(foreign to 1, advance = mapOf(old to 1600)) is OrderResult.Invalid)
        service.clearCart()
        val used = (place(foreign to 1, advance = mapOf(old to 1500), confirmed = false) as OrderResult.Ok).ids.single()
        assertEquals(1500, received(used))
        assertEquals(2400, money.toSettle().advanceTotal)
        assertEquals(cashBefore.first + 1500, cash().first)

        // Credit stays with its own wholesaler.
        service.markSent(used); service.confirm(used)
        assertTrue(service.payWholesaler(used, PayMethod.UPI, "", mapOf(old to 100)) is OrderResult.Invalid)
        sendAndPay(plain)
        val mine = order(jari to 1)
        service.markSent(mine); service.confirm(mine)
        assertTrue(service.payWholesaler(mine, PayMethod.UPI, "", mapOf(old to 751)) is OrderResult.Invalid)
        assertEquals(OrderResult.Ok(), service.payWholesaler(mine, PayMethod.UPI, "", mapOf(old to 500)))
        assertEquals(750, paidOut(mine))
        assertEquals(2750, money.toSettle().creditTotal)
        assertEquals(2750, wholesalers.ledger(w)!!.credit)
    }

    @Test fun anotherCustomerCannotSpendTheAdvance() = runBlocking {
        val old = paidOrder()
        service.cancel(old, Money.OUT_OF_STOCK)
        val other = db.customerDao().insert(Customer(name = "Meera"))
        assertNotNull(money.checkAdvance(other, mapOf(old to 100)))
        assertNull(money.checkAdvance(asha, mapOf(old to 100)))
    }

    @Test fun bulkPayUsesCreditPerOrderAndCountsOnlyCash() = runBlocking {
        val old = paidOrder()
        service.cancel(old, Money.OUT_OF_STOCK)
        val one = order(jari to 1)
        val two = order(paithani to 1)
        listOf(one, two).forEach { service.markSent(it); service.confirm(it) }
        assertNull(wholesalers.markPaid(w, listOf(one, two), PayMethod.UPI, mapOf(one to mapOf(old to 800))))
        assertEquals(1150, wholesalers.markPaid(w, listOf(one, two), PayMethod.UPI, mapOf(one to mapOf(old to 600))))
        assertEquals(750, paidOut(one))
        assertEquals(1000, paidOut(two))
        assertEquals(2650, wholesalers.ledger(w)!!.credit)
        assertNull("a second tap pays nothing", wholesalers.markPaid(w, listOf(one, two), PayMethod.UPI))
    }

    @Test fun undoPutsEverythingBackOnce() = runBlocking {
        val id = paidOrder()
        val cashBefore = cash()
        val p = part(id)
        assertEquals(OrderResult.Ok(listOf(id)), money.undo(p))
        assertEquals(3900 to 3250, o(id).sellingPrice to o(id).wholesalePrice)
        assertEquals(3, lines(id).first { it.sareeId == jari }.quantity)
        assertEquals(3900 to 3250, received(id) to paidOut(id))
        assertEquals(0 to 0, received(p) to paidOut(p))
        assertNotNull(o(p).undoneAt)
        assertEquals(0, money.toSettle().advanceTotal)
        assertEquals(cashBefore, cash())
        assertTrue(money.undo(p) is OrderResult.Invalid)
    }

    @Test fun undoIsRefusedAfterShippingCancellingUsingOrRefunding() = runBlocking {
        val shipped = paidOrder()
        val a = part(shipped)
        service.ship(shipped, "India Post", "X1")
        assertTrue(money.undo(a) is OrderResult.Invalid)

        val cancelled = paidOrder()
        val b = part(cancelled)
        service.cancel(cancelled, Money.CUSTOMER_CANCELLED)
        assertTrue(money.undo(b) is OrderResult.Invalid)

        val used = paidOrder()
        val c = part(used)
        assertTrue(place(foreign to 1, advance = mapOf(c to 100)) is OrderResult.Ok)
        assertTrue(money.undo(c) is OrderResult.Invalid)

        val refunded = paidOrder()
        val d = part(refunded)
        assertEquals(OrderResult.Ok(), money.refundCredit(d, 100, 750, PayMethod.UPI))
        assertTrue(money.undo(d) is OrderResult.Invalid)
    }

    @Test fun refundsReduceTheBalanceAndTheNetFiguresOnce() = runBlocking {
        val id = paidOrder()
        service.cancel(id, Money.OUT_OF_STOCK)
        assertEquals(OrderResult.Ok(), money.refundAdvance(id, 900, 3900, PayMethod.UPI))
        assertTrue("the old figure is refused", money.refundAdvance(id, 900, 3900, PayMethod.UPI) is OrderResult.Invalid)
        assertTrue(money.refundAdvance(id, 3001, 3000, PayMethod.UPI) is OrderResult.Invalid)
        assertEquals(OrderResult.Ok(), money.refundCredit(id, 250, 3250, PayMethod.CASH))
        assertEquals(3000, money.toSettle().advanceTotal)
        assertEquals(3000, money.toSettle().creditTotal)
        val home = HomeService(db).numbers(0, HomePeriod.MONTH)
        assertEquals(3000 to 900, home.received to home.refundedToCustomers)
        assertEquals(3000 to 250, home.paidOut to home.refundedByWholesalers)
    }

    @Test fun aLoweredPriceCanBeRefundedUpToTheExtra() = runBlocking {
        val id = order(jari to 1)
        val line = lines(id).single().id
        service.editPrices(id, listOf(PriceEdit(line, null, 800)), changeCustomer = true, confirm = false)
        assertEquals(100, money.overpaid(id))
        assertTrue(money.refundOverpaid(id, 101, 100, PayMethod.UPI) is OrderResult.Invalid)
        assertEquals(OrderResult.Ok(), money.refundOverpaid(id, 100, 100, PayMethod.UPI))
        assertEquals(0, money.overpaid(id))
        assertEquals(800, received(id))
        assertEquals(0, money.toSettle().advanceTotal)
    }

    @Test fun moneyBlocksArchivingAndDeleting() = runBlocking {
        val id = paidOrder()
        service.cancel(id, Money.OUT_OF_STOCK)
        assertTrue(service.setArchived(id, true) is OrderResult.Invalid)
        assertTrue(!customers.delete(asha))
        money.refundAdvance(id, 3900, 3900, PayMethod.UPI)
        money.refundCredit(id, 3250, 3250, PayMethod.UPI)
        assertEquals(OrderResult.Ok(), service.setArchived(id, true))
        assertTrue("settled history is still history", !customers.delete(asha))
        assertEquals(2, db.paymentDao().forOrder(id).count { it.kind == PaymentKind.REFUND })
    }

    @Test fun aCustomerWithoutPaymentsCanStillBeDeleted() = runBlocking {
        val id = order(jari to 1)
        db.openHelper.writableDatabase.execSQL("DELETE FROM payment")
        service.cancel(id)
        assertTrue(customers.delete(asha))
    }

    @Test fun oldCancelledMoneyCountsOnlyAfterBothSidesAreAnswered() = runBlocking {
        val id = paidOrder()
        service.cancel(id, Money.OUT_OF_STOCK)
        db.orderDao().update(o(id).copy(moneyReviewedAt = null, cancelReason = "", cancelledAt = null))
        assertEquals(listOf(id), money.toSettle().toReview.map { it.id })
        assertEquals(0, money.toSettle().advanceTotal)
        assertNotNull(money.checkAdvance(asha, mapOf(id to 100)))
        assertTrue(money.refundAdvance(id, 1, 0, PayMethod.UPI) is OrderResult.Invalid)
        assertTrue(money.review(id, ReviewAnswer.Held, null) is OrderResult.Invalid)

        assertEquals(OrderResult.Ok(), money.review(id, ReviewAnswer.Held, ReviewAnswer.Later))
        assertNull(o(id).moneyReviewedAt)
        assertEquals(OrderResult.Ok(), money.review(id, ReviewAnswer.Held, ReviewAnswer.Refunded(250, PayMethod.CASH)))
        assertNotNull(o(id).moneyReviewedAt)
        assertEquals(3900 to 3000, money.toSettle().advanceTotal to money.toSettle().creditTotal)
        assertTrue(money.review(id, ReviewAnswer.Held, ReviewAnswer.Held) is OrderResult.Invalid)
    }

    @Test fun aSpentCreditShowsInHistoryWithoutCountingAsCash() = runBlocking {
        val old = paidOrder()
        service.cancel(old, Money.OUT_OF_STOCK)
        val next = order(jari to 1)
        service.markSent(next); service.confirm(next)
        service.payWholesaler(next, PayMethod.UPI, "", mapOf(old to 750))
        val ledger = wholesalers.ledger(w)!!
        assertEquals(2, ledger.history.size)
        assertEquals(3250, ledger.paidThisMonth)
    }
}
