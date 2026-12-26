package com.saayu.collection

import com.saayu.collection.data.OrderItem
import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.Payment
import com.saayu.collection.data.PaymentDirection
import com.saayu.collection.data.SareeOrder
import com.saayu.collection.domain.HomePeriod
import com.saayu.collection.domain.HomeStats
import com.saayu.collection.domain.OrderRules.DAY_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class HomeStatsTest {
    private val zone = TimeZone.getTimeZone("Asia/Kolkata")
    private val now = Calendar.getInstance(zone).apply { set(2026, Calendar.DECEMBER, 21, 15, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    private val startOfMonth = Calendar.getInstance(zone).apply { set(2026, Calendar.DECEMBER, 1, 0, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    private val sareeOf = mapOf(1L to 10L, 2L to 20L) // saree id to wholesaler id

    private fun order(
        id: Long, sareeId: Long = 1, status: OrderStatus = OrderStatus.PLACED, selling: Int = 1000, wholesale: Int = 800,
        orderedAt: Long = now, sentAt: Long? = null, deliveredAt: Long? = null, expectedAt: Long? = null,
    ) = SareeOrder(id = id, customerId = 1, sareeId = sareeId, sellingPrice = selling, wholesalePrice = wholesale, status = status,
        orderedAt = orderedAt, sentToWholesalerAt = sentAt, deliveredAt = deliveredAt, expectedAt = expectedAt)

    private fun pay(orderId: Long, amount: Int, dir: PaymentDirection, at: Long = now) =
        Payment(orderId = orderId, direction = dir, amount = amount, paidAt = at)

    private fun item(orderId: Long, unit: Int, wholesale: Int, qty: Int) =
        OrderItem(orderId = orderId, sareeId = 1, quantity = qty, unitPrice = unit, unitWholesalePrice = wholesale)

    private fun run(orders: List<SareeOrder>, items: List<OrderItem> = emptyList(), payments: List<Payment> = emptyList(), w: Long = 0, p: HomePeriod = HomePeriod.MONTH) =
        HomeStats.compute(orders, items, payments, sareeOf, w, p, now, zone)

    @Test fun rangesAreTheLocalDayAndMonth() {
        val month = HomeStats.range(HomePeriod.MONTH, now, zone)
        assertEquals(startOfMonth, month.first)
        assertEquals(startOfMonth + 31 * DAY_MS, month.last + 1)
        val day = HomeStats.range(HomePeriod.TODAY, now, zone)
        assertEquals(DAY_MS, day.last + 1 - day.first)
        assertTrue(now in day)
    }

    @Test fun countsFollowOrderStates() {
        val orders = listOf(
            order(1, status = OrderStatus.PLACED), // paid in full below: to send
            order(2, status = OrderStatus.SENT_TO_WHOLESALER, sentAt = now - 10 * DAY_MS, expectedAt = now - DAY_MS), // delayed
            order(3, status = OrderStatus.CONFIRMED, sentAt = now - DAY_MS), // paid to wholesaler below: awaiting shipment
        )
        val payments = listOf(pay(1, 1000, PaymentDirection.IN), pay(3, 1000, PaymentDirection.IN), pay(3, 800, PaymentDirection.OUT))
        val n = run(orders, payments = payments)
        assertEquals(1, n.delayed); assertEquals(1, n.toSend); assertEquals(1, n.awaitingShipment)
        assertFalse(n.allCaughtUp)
    }

    @Test fun profitCountsDeliveredOrdersByDeliveryDateWithQuantities() {
        val orders = listOf(
            order(1, status = OrderStatus.DELIVERED, deliveredAt = now, orderedAt = now - 40 * DAY_MS),
            order(2, status = OrderStatus.DELIVERED, deliveredAt = now - 40 * DAY_MS), // delivered last month: out of range
            order(3, status = OrderStatus.SHIPPED), // undelivered
            order(4, status = OrderStatus.CANCELLED),
        )
        val items = listOf(item(1, 1000, 800, 2), item(1, 500, 400, 1), item(3, 900, 100, 1))
        // Delivered profit counts paid orders; unpaid ones are on their own line (PartPaymentTest).
        val paid = listOf(pay(1, 1000, PaymentDirection.IN), pay(2, 1000, PaymentDirection.IN))
        assertEquals(2 * 200 + 100, run(orders, items, paid).deliveredProfit)
        assertEquals(500, run(orders, items, paid, p = HomePeriod.TODAY).deliveredProfit)
    }

    @Test fun unrealisedProfitIsEveryOrderNotDeliveredOrCancelled() {
        val orders = listOf(
            order(1, orderedAt = now - 40 * DAY_MS), // old and unpaid: still counted
            order(2, status = OrderStatus.SHIPPED),
            order(3, status = OrderStatus.DELIVERED, deliveredAt = now),
            order(4, status = OrderStatus.CANCELLED),
            order(5, sareeId = 2), // the other wholesaler
        )
        val n = run(orders, listOf(item(2, 900, 700, 3)), w = 10, p = HomePeriod.TODAY)
        assertEquals(200 + 600, n.unrealisedProfit)
        assertEquals(2, n.undeliveredOrders)
        assertEquals(3, run(orders).undeliveredOrders)
    }

    @Test fun profitFallsBackToOrderTotalsWithoutLines() {
        val delivered = listOf(order(1, status = OrderStatus.DELIVERED, deliveredAt = now))
        assertEquals(200, run(delivered, payments = listOf(pay(1, 1000, PaymentDirection.IN))).deliveredProfit)
    }

    @Test fun ordersPlacedUsesOrderDateAndSkipsCancelled() {
        val orders = listOf(
            order(1, orderedAt = now),
            order(2, orderedAt = now - 5 * DAY_MS),
            order(3, orderedAt = now, status = OrderStatus.CANCELLED),
            order(4, orderedAt = startOfMonth - DAY_MS),
        )
        assertEquals(2, run(orders).ordersPlaced)
        assertEquals(1, run(orders, p = HomePeriod.TODAY).ordersPlaced)
    }

    @Test fun paymentsUseTheirOwnDateAndDirection() {
        val orders = listOf(order(1, orderedAt = now - 60 * DAY_MS))
        val payments = listOf(
            pay(1, 500, PaymentDirection.IN, now), pay(1, 300, PaymentDirection.IN, now - 3 * DAY_MS),
            pay(1, 200, PaymentDirection.OUT, now), pay(1, 700, PaymentDirection.IN, startOfMonth - DAY_MS),
        )
        val month = run(orders, payments = payments)
        assertEquals(800, month.received); assertEquals(200, month.paidOut)
        val day = run(orders, payments = payments, p = HomePeriod.TODAY)
        assertEquals(500, day.received); assertEquals(200, day.paidOut)
    }

    @Test fun owedIgnoresThePeriodAndSubtractsPayments() {
        val orders = listOf(
            order(1, status = OrderStatus.SHIPPED, sentAt = now - 90 * DAY_MS, orderedAt = now - 90 * DAY_MS),
            order(2, status = OrderStatus.SENT_TO_WHOLESALER, sentAt = now),
            order(3, status = OrderStatus.PLACED), // not sent yet: nothing owed
        )
        val payments = listOf(pay(1, 300, PaymentDirection.OUT, now - 80 * DAY_MS))
        assertEquals(500 + 800, run(orders, payments = payments, p = HomePeriod.TODAY).owed)
    }

    @Test fun wholesalerFilterScopesEverythingWithoutDoubleCounting() {
        val orders = listOf(
            order(1, sareeId = 1, status = OrderStatus.SENT_TO_WHOLESALER, sentAt = now),
            order(2, sareeId = 2, status = OrderStatus.SENT_TO_WHOLESALER, sentAt = now),
        )
        val payments = listOf(pay(1, 1000, PaymentDirection.IN), pay(2, 1000, PaymentDirection.IN))
        val all = run(orders, payments = payments)
        val a = run(orders, payments = payments, w = 10)
        val b = run(orders, payments = payments, w = 20)
        assertEquals(2000, all.received)
        assertEquals(1000, a.received); assertEquals(1000, b.received)
        assertEquals(all.owed, a.owed + b.owed)
        assertEquals(all.ordersPlaced, a.ordersPlaced + b.ordersPlaced)
    }

    @Test fun emptyDataIsAllZeroAndCaughtUp() {
        val n = run(emptyList())
        assertEquals(0, n.deliveredProfit); assertEquals(0, n.owed); assertTrue(n.allCaughtUp)
    }
}
