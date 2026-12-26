package com.saayu.collection.data

import com.saayu.collection.domain.HomePeriod
import com.saayu.collection.domain.Money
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

/** The wholesaler account: each source of credit, its use and refunds, against a real database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WholesalerAccountTest {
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

    private suspend fun account() = wholesalers.account(w)!!
    /** The account must agree with the balances used everywhere else. */
    private suspend fun agrees() {
        val a = account()
        assertEquals(money.toSettle(w).creditTotal, a.credit)
        assertEquals(a.credit, a.history.firstOrNull()?.held ?: 0)
        a.history.zipWithNext().forEach { (newer, older) -> assertEquals(newer.held, older.held + newer.change) }
        assertEquals(a.credit, wholesalers.manageList().firstOrNull { it.wholesaler.id == w }?.credit ?: 0)
    }

    @Test fun aCancellationNobodyPaidTheWholesalerForIsNotCredit() = runBlocking {
        val id = order(paithani to 1)
        money.cancel(id, Money.OUT_OF_STOCK)
        assertTrue(account().outstanding.isEmpty() && account().settled.isEmpty() && account().history.isEmpty())
        agrees()
    }

    @Test fun eachOrderShowsItsOwnCreditUseAndRefunds() = runBlocking {
        val first = order(paithani to 2); sendAndPay(first); money.cancel(first, Money.OUT_OF_STOCK)
        val second = order(jari to 1); sendAndPay(second); money.cancel(second, "Other: weaving defect")
        val next = order(jari to 1); service.markSent(next); service.confirm(next)
        assertEquals(750, wholesalers.markPaid(w, listOf(next), PayMethod.UPI, mapOf(next to mapOf(first to 750)))?.let { 750 - it })
        money.refundCredit(second, 300, 750, PayMethod.CASH, "given back")

        val a = account()
        assertEquals(listOf(first, second), a.outstanding.map { it.source.order.id })
        assertEquals(listOf(2000, 750, 0, 1250), a.outstanding[0].source.run { listOf(credit, used, refunded, remaining) })
        assertEquals(listOf(750, 0, 300, 450), a.outstanding[1].source.run { listOf(credit, used, refunded, remaining) })
        assertEquals(1700, a.credit)
        assertEquals("Other: weaving defect", a.outstanding[1].source.order.cancelReason)
        assertEquals(listOf("Paithani" to 2), a.outstanding[0].lines.map { it.name to it.quantity })
        assertEquals(next, a.history.first { it.kind == com.saayu.collection.domain.CreditEventKind.USED }.usedOn)
        assertEquals("given back", a.history.first { it.kind == com.saayu.collection.domain.CreditEventKind.REFUNDED }.note)
        agrees()

        money.refundCredit(second, 450, 450, PayMethod.CASH)
        assertEquals(listOf(second), account().settled.map { it.source.order.id })
        assertEquals(1250, account().credit)
        agrees()
    }

    @Test fun owedIsNeverTakenOffTheCredit() = runBlocking {
        val gone = order(paithani to 1); sendAndPay(gone); money.cancel(gone, Money.CUSTOMER_CANCELLED)
        val waiting = order(jari to 1); service.markSent(waiting)
        val a = account()
        assertEquals(1000, a.credit); assertEquals(750, a.owed); assertEquals(1, a.owingCount)
    }

    @Test fun partCancellationsAndUndoAreNotCountedTwice() = runBlocking {
        val id = order(paithani to 3); sendAndPay(id)
        val part = (money.cancelUnits(CancelUnits(id, mapOf(lines(id).single().id to 1), Money.OUT_OF_STOCK, money.plan(id, mapOf(lines(id).single().id to 1))!!.snapshot)) as OrderResult.Ok).ids.single()
        assertEquals(1000, account().credit)
        money.cancel(id, Money.CUSTOMER_CANCELLED)
        val a = account()
        assertEquals(listOf(2000, 1000), a.outstanding.map { it.source.credit })
        assertEquals(listOf(0, 0), a.outstanding.map { it.source.used })
        assertEquals(listOf(id, part), a.outstanding.map { it.source.order.id })
        agrees()

        val other = order(jari to 2); sendAndPay(other)
        val line = lines(other).single().id
        val cut = (money.cancelUnits(CancelUnits(other, mapOf(line to 1), Money.OUT_OF_STOCK, money.plan(other, mapOf(line to 1))!!.snapshot)) as OrderResult.Ok).ids.single()
        assertTrue(money.undo(cut) is OrderResult.Ok)
        assertEquals(3000, account().credit)
        money.cancel(other, Money.OUT_OF_STOCK)
        assertEquals(1500, account().outstanding.single { it.source.order.id == other }.source.credit)
        agrees()
    }

    @Test fun creditUsedOnAnOrderThatIsThenCancelledComesBackThere() = runBlocking {
        val first = order(paithani to 1); sendAndPay(first); money.cancel(first, Money.OUT_OF_STOCK)
        val next = order(jari to 2); service.markSent(next); service.confirm(next)
        wholesalers.markPaid(w, listOf(next), PayMethod.UPI, mapOf(next to mapOf(first to 1000)))
        money.cancel(next, Money.OUT_OF_STOCK)
        val a = account()
        assertEquals(listOf(first), a.settled.map { it.source.order.id })
        assertEquals(1500, a.outstanding.single().source.credit)
        assertEquals(1500, a.credit)
        agrees()
    }

    @Test fun anArchivedWholesalerStaysListedWithAndWithoutMoney() = runBlocking {
        val id = order(paithani to 1); sendAndPay(id); money.cancel(id, Money.OUT_OF_STOCK)
        wholesalers.archive(w)
        assertEquals(1000, wholesalers.manageList().single { it.wholesaler.id == w }.credit)
        assertTrue(wholesalers.overview().none { it.wholesaler.id == w })
        money.refundCredit(id, 1000, 1000, PayMethod.UPI)
        val after = wholesalers.manageList().single { it.wholesaler.id == w }
        assertTrue(after.wholesaler.isArchived)
        assertEquals(0, after.credit)
        assertTrue(wholesalers.overview().none { it.wholesaler.id == w })
    }

    @Test fun anotherWholesalersCreditIsNotShown() = runBlocking {
        val id = order(foreign to 1); sendAndPay(id); money.cancel(id, Money.OUT_OF_STOCK)
        assertEquals(0, account().credit)
        assertEquals(1300, wholesalers.account(otherW)!!.credit)
    }

    @Test fun thumbnailsUseTheOrderedColorElseTheMainPhotoMarked() = runBlocking {
        db.sareePhotoDao().insert(SareePhoto(sareeId = paithani, filePath = "main.jpg", sortOrder = 0))
        db.sareePhotoDao().insert(SareePhoto(sareeId = paithani, filePath = "red.jpg", sortOrder = 1))
        db.sareeColorDao().insert(SareeColor(sareeId = paithani, colorName = "Red", photoPath = "red.jpg"))
        service.addToCart(paithani, "Red", 1, startNew = false)
        service.addToCart(paithani, "Green", 1, startNew = false)
        val id = (service.place(PlaceRequest(asha, address, paidConfirmed = true)) as OrderResult.Ok).ids.single()
        sendAndPay(id); money.cancel(id, Money.OUT_OF_STOCK)
        val shown = account().outstanding.single().lines.associate { it.color to (it.pic.path to it.pic.mainOnly) }
        assertEquals("red.jpg" to false, shown.getValue("Red"))
        assertEquals("main.jpg" to true, shown.getValue("Green"))
    }
}
