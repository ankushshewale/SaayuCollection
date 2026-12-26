package com.saayu.collection.domain

import com.saayu.collection.data.OrderItem
import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.Payment
import com.saayu.collection.data.PaymentDirection
import com.saayu.collection.data.SareeOrder
import java.util.Calendar
import java.util.TimeZone

enum class HomePeriod(val label: String) { MONTH("This month"), TODAY("Today") }

/** Everything the Home dashboard shows. Counts and dues are for all dates; the rest follow the chosen period. */
data class HomeNumbers(
    val delayed: Int = 0,
    val toSend: Int = 0,
    val awaitingShipment: Int = 0,
    val deliveredProfit: Int = 0,
    val ordersPlaced: Int = 0,
    val received: Int = 0,
    val paidOut: Int = 0,
    val owed: Int = 0,
    /** Profit on orders not delivered yet (and not cancelled), for all dates. */
    val unrealisedProfit: Int = 0,
    val undeliveredOrders: Int = 0,
    /** Money really returned in the period; [received] and [paidOut] already have it taken off. */
    val refundedToCustomers: Int = 0,
    val refundedByWholesalers: Int = 0,
    /** Profit of delivered orders not paid for yet; it joins [deliveredProfit] once they are. */
    val unpaidProfit: Int = 0,
    val unpaidOrders: Int = 0,
    /** Balances customers still owe, on orders of any date. */
    val toReceive: Int = 0,
    val toReceiveOrders: Int = 0,
) {
    val allCaughtUp: Boolean get() = delayed == 0 && toSend == 0 && awaitingShipment == 0
}

/**
 * The Home dashboard figures. An order belongs to the wholesaler of its saree (all lines of an order share one
 * wholesaler), so filtering orders, and the payments on them, by wholesaler counts nothing twice.
 */
object HomeStats {
    /** [from, to) in milliseconds for the period that contains [now]. */
    fun range(period: HomePeriod, now: Long, zone: TimeZone = TimeZone.getDefault()): LongRange {
        val c = Calendar.getInstance(zone).apply { timeInMillis = now }
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        if (period == HomePeriod.MONTH) c.set(Calendar.DAY_OF_MONTH, 1)
        val start = c.timeInMillis
        if (period == HomePeriod.MONTH) c.add(Calendar.MONTH, 1) else c.add(Calendar.DAY_OF_MONTH, 1)
        return start until c.timeInMillis
    }

    /** Gross profit of an order: (selling - wholesale) per unit times quantity. Orders with no stored lines use their totals. */
    fun profit(order: SareeOrder, items: List<OrderItem>): Int =
        if (items.isEmpty()) OrderDays.profit(order.sellingPrice, order.wholesalePrice)
        else items.sumOf { (it.unitPrice - it.unitWholesalePrice) * it.quantity - it.discount }

    /**
     * @param wholesalerOfSaree saree id to wholesaler id, used to find each order's wholesaler.
     * @param wholesalerId 0 means all wholesalers.
     */
    fun compute(
        orders: List<SareeOrder>,
        items: List<OrderItem>,
        payments: List<Payment>,
        wholesalerOfSaree: Map<Long, Long>,
        wholesalerId: Long,
        period: HomePeriod,
        now: Long,
        zone: TimeZone = TimeZone.getDefault(),
        holds: List<com.saayu.collection.data.AdvanceHold> = emptyList(),
    ): HomeNumbers {
        val mine = orders.filter { wholesalerId == 0L || wholesalerOfSaree[it.sareeId] == wholesalerId }
        val mineIds = mine.map { it.id }.toSet()
        val inPay = payments.filter { it.orderId in mineIds && it.direction == PaymentDirection.IN }
        val outPay = payments.filter { it.orderId in mineIds && it.direction == PaymentDirection.OUT }
        val receivedByOrder = mine.associate { it.id to OrderRules.received(it, inPay, holds) }
        val paidByOrder = outPay.groupBy { it.orderId }.mapValues { e -> e.value.sumOf { it.amount } }
        val itemsByOrder = items.groupBy { it.orderId }
        val r = range(period, now, zone)

        val states = mine.associate { it.id to OrderRules.state(it, receivedByOrder[it.id] ?: 0, now, paidByOrder[it.id] ?: 0) }
        val undelivered = mine.filter { it.status != OrderStatus.DELIVERED && it.status != OrderStatus.CANCELLED }
        val delivered = mine.filter { it.status == OrderStatus.DELIVERED && it.deliveredAt != null && it.deliveredAt in r }
        val (paid, unpaid) = delivered.partition { OrderRules.due(it, receivedByOrder[it.id] ?: 0) == 0 }
        val dues = mine.map { OrderRules.due(it, receivedByOrder[it.id] ?: 0) }.filter { it > 0 }
        return HomeNumbers(
            delayed = states.values.count { it == OrderState.DELAYED },
            toSend = states.values.count { it == OrderState.TO_SEND },
            awaitingShipment = states.values.count { it == OrderState.READY_TO_SHIP },
            deliveredProfit = paid.sumOf { profit(it, itemsByOrder[it.id].orEmpty()) },
            unpaidProfit = unpaid.sumOf { profit(it, itemsByOrder[it.id].orEmpty()) },
            unpaidOrders = unpaid.size,
            toReceive = dues.sum(),
            toReceiveOrders = dues.size,
            ordersPlaced = mine.count { it.status != OrderStatus.CANCELLED && it.orderedAt in r },
            received = Money.cash(inPay.filter { it.paidAt in r }, PaymentDirection.IN),
            paidOut = Money.cash(outPay.filter { it.paidAt in r }, PaymentDirection.OUT),
            refundedToCustomers = Money.refunded(inPay.filter { it.paidAt in r }, PaymentDirection.IN),
            refundedByWholesalers = Money.refunded(outPay.filter { it.paidAt in r }, PaymentDirection.OUT),
            owed = mine.sumOf { Ledger.owed(it, paidByOrder[it.id] ?: 0) },
            unrealisedProfit = undelivered.sumOf { profit(it, itemsByOrder[it.id].orEmpty()) },
            undeliveredOrders = undelivered.size,
        )
    }
}
