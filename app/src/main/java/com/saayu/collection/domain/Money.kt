package com.saayu.collection.domain

import com.saayu.collection.data.AdvanceHold
import com.saayu.collection.data.OrderItem
import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.Payment
import com.saayu.collection.data.PaymentDirection
import com.saayu.collection.data.PaymentKind
import com.saayu.collection.data.SareeOrder

/** Money held on one cancelled order. */
data class Balance(val order: SareeOrder, val amount: Int)

/** Customer advances (money held for customers) and wholesaler credits (money wholesalers hold), never netted. */
data class MoneyToSettle(val advances: List<Balance> = emptyList(), val credits: List<Balance> = emptyList(), val toReview: List<SareeOrder> = emptyList()) {
    val advanceTotal: Int get() = advances.sumOf { it.amount }
    val creditTotal: Int get() = credits.sumOf { it.amount }
}

/** How much of one side's payments may move with the sarees being cancelled. Fixed when [min] equals [max]. */
data class MoveRange(val min: Int, val max: Int) {
    val fixed: Boolean get() = min == max
}

/**
 * The rules for money on cancelled orders. Balances are never stored: they are added up from payment rows, and
 * rows are only ever added.
 */
object Money {
    const val OUT_OF_STOCK = "Out of stock"
    const val CUSTOMER_CANCELLED = "Customer cancelled"
    const val OTHER = "Other"

    fun sum(payments: List<Payment>, orderId: Long, direction: PaymentDirection): Int =
        payments.filter { it.orderId == orderId && it.direction == direction }.sumOf { it.amount }

    /** Real money received or paid: transfers between orders are not cash, refunds count against it. */
    fun cash(payments: List<Payment>, direction: PaymentDirection): Int =
        payments.filter { it.direction == direction && it.kind != PaymentKind.TRANSFER }.sumOf { it.amount }

    /** Money really returned, as a positive figure. */
    fun refunded(payments: List<Payment>, direction: PaymentDirection): Int =
        -payments.filter { it.direction == direction && it.kind == PaymentKind.REFUND }.sumOf { it.amount }

    /** A cancelled order from before this feature that has payments nobody has looked at yet. */
    fun needsReview(order: SareeOrder, payments: List<Payment>): Boolean =
        order.status == OrderStatus.CANCELLED && order.moneyReviewedAt == null &&
            (sum(payments, order.id, PaymentDirection.IN) != 0 || sum(payments, order.id, PaymentDirection.OUT) != 0)

    /** The excess of an order kept for the customer with their agreement and not yet used, reapplied or refunded. */
    fun heldAside(orderId: Long, holds: List<AdvanceHold>): Int = holds.filter { it.orderId == orderId }.sumOf { it.amount }.coerceAtLeast(0)

    /**
     * Usable money on an order: all of a cancelled and reviewed order's money, or the customer advance held on a
     * live one. A cancelled order counts its payments only, so kept money is never counted twice.
     */
    fun held(order: SareeOrder, payments: List<Payment>, direction: PaymentDirection, holds: List<AdvanceHold>): Int = when {
        order.status == OrderStatus.CANCELLED ->
            if (order.moneyReviewedAt == null) 0 else sum(payments, order.id, direction).coerceAtLeast(0)
        direction == PaymentDirection.IN -> minOf(heldAside(order.id, holds), sum(payments, order.id, direction)).coerceAtLeast(0)
        else -> 0
    }

    /** What placing an order with an advance will do: from each source order, in cash, and what stays held. */
    data class AdvanceUse(val perSource: Map<Long, Int>, val used: Int, val cash: Int, val left: Int)

    /** [available] is what each source order holds; [chosen] has the amounts picked for each order being placed. */
    fun advanceUse(total: Int, available: Map<Long, Int>, chosen: Collection<Map<Long, Int>>): AdvanceUse {
        val perSource = chosen.flatMap { it.entries }.filter { it.value > 0 }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }.toSortedMap()
        val used = perSource.values.sum()
        return AdvanceUse(perSource, used, (total - used).coerceAtLeast(0), (available.values.sum() - used).coerceAtLeast(0))
    }

    /** Money reused between [order] and another order that is not its split: what was taken from or given to it. */
    data class Reuse(val orderId: Long, val advance: Int, val credit: Int)

    /**
     * Reuse seen from [order]: [incoming] true lists the orders it replaces (money came in from them), false the
     * orders that replaced it (money went out to them). Moves to or from its own cancelled parts are not reuse.
     */
    fun reuse(order: SareeOrder, orders: List<SareeOrder>, payments: List<Payment>, incoming: Boolean): List<Reuse> {
        val related = orders.filter { it.splitFromOrderId == order.id }.map { it.id }.toSet() + order.splitFromOrderId
        return payments.filter {
            it.orderId == order.id && it.kind == PaymentKind.TRANSFER && it.linkedOrderId !in related &&
                (if (incoming) it.amount > 0 else it.amount < 0)
        }.groupBy { it.linkedOrderId }.toSortedMap().map { (id, rows) ->
            fun total(d: PaymentDirection) = kotlin.math.abs(rows.filter { it.direction == d }.sumOf { it.amount })
            Reuse(id, total(PaymentDirection.IN), total(PaymentDirection.OUT))
        }
    }

    /**
     * @param wholesalerId 0 means all wholesalers; otherwise both sides follow the source order's wholesaler.
     */
    fun toSettle(
        orders: List<SareeOrder>, payments: List<Payment>, wholesalerOfSaree: Map<Long, Long>, wholesalerId: Long, holds: List<AdvanceHold>,
    ): MoneyToSettle {
        val byOrder = payments.groupBy { it.orderId }
        val mine = orders.filter { wholesalerId == 0L || wholesalerOfSaree[it.sareeId] == wholesalerId }.sortedBy { it.id }
        val cancelled = mine.filter { it.status == OrderStatus.CANCELLED }
        fun balances(direction: PaymentDirection) =
            mine.mapNotNull { o -> held(o, byOrder[o.id].orEmpty(), direction, holds).takeIf { it > 0 }?.let { Balance(o, it) } }
        return MoneyToSettle(
            balances(PaymentDirection.IN), balances(PaymentDirection.OUT),
            cancelled.filter { needsReview(it, byOrder[it.id].orEmpty()) },
        )
    }

    /**
     * How much paid money goes with [removed] rupees of sarees taken out of an order of [total], of which [paid]
     * was paid. Nothing is pro-rated: fully paid moves exactly [removed], nothing paid moves nothing, and in between
     * the person chooses within this range. Money paid over the total stays on the order.
     */
    fun moveRange(total: Int, paid: Int, removed: Int): MoveRange {
        val overpaid = (paid - total).coerceAtLeast(0)
        val max = minOf(paid, removed).coerceAtLeast(0)
        val min = (paid - overpaid - (total - removed)).coerceIn(0, max)
        return MoveRange(min, max)
    }

    /** A partial cancellation can be undone only before the original moves on and while the moved money is untouched. */
    fun undoBlocker(part: SareeOrder, original: SareeOrder?, partPayments: List<Payment>): String? = when {
        part.status != OrderStatus.CANCELLED || part.splitFromOrderId == 0L -> "Only a partly cancelled order can be undone"
        part.undoneAt != null -> "This was already undone"
        original == null -> "The original order no longer exists"
        original.status == OrderStatus.SHIPPED || original.status == OrderStatus.DELIVERED -> "Order #${original.id} has shipped, so this cannot be undone"
        original.status == OrderStatus.CANCELLED -> "Order #${original.id} was cancelled, so this cannot be undone"
        part.archivedAt != null -> "Unarchive this order first"
        partPayments.any { it.kind != PaymentKind.TRANSFER || it.linkedOrderId != original.id || it.amount < 0 } ->
            "Some of this money was used or refunded, so it cannot be undone"
        else -> null
    }

    /** What an order was when a sheet was opened, so a change made elsewhere is not written over. */
    fun snapshot(order: SareeOrder, items: List<OrderItem>, payments: List<Payment>): String =
        listOf(
            order.status.name, order.sellingPrice, order.wholesalePrice, order.issueNote.isBlank(),
            sum(payments, order.id, PaymentDirection.IN), sum(payments, order.id, PaymentDirection.OUT),
            items.sortedBy { it.id }.joinToString(",") { "${it.id}:${it.quantity}:${it.unitPrice}:${it.unitWholesalePrice}:${it.discount}" },
        ).joinToString("|")

    /** One row of the money history, in words. */
    fun label(p: Payment): String = when (p.kind) {
        PaymentKind.CASH -> if (p.direction == PaymentDirection.IN) "Received from customer" else "Paid to supplier"
        PaymentKind.REFUND -> if (p.direction == PaymentDirection.IN) "Refunded to customer" else "Refunded by supplier"
        PaymentKind.TRANSFER -> {
            val side = if (p.direction == PaymentDirection.IN) "customer money" else "supplier money"
            if (p.amount >= 0) "Moved from order #${p.linkedOrderId} ($side)" else "Moved to order #${p.linkedOrderId} ($side)"
        }
    }

    /** The offered note to a customer about cancelled sarees. It is only ever opened in WhatsApp, never sent by itself. */
    fun customerNote(customerName: String, sarees: List<String>, reason: String, held: Int): String {
        val first = customerName.trim().substringBefore(' ')
        val what = sarees.joinToString(", ").ifEmpty { "your saree" }
        val why = if (reason == OUT_OF_STOCK) "is out of stock and has been cancelled" else "has been cancelled"
        val money = if (held > 0) " We are holding ${Pricing.rupees(held)} for you, to use on another saree." else ""
        return (if (first.isEmpty()) "Hi!" else "Hi $first!") + " Sorry, $what $why.$money Thank you!"
    }

    /** The same news for the wholesaler. */
    fun wholesalerNote(orderId: Long, lines: List<String>, reason: String, credit: Int): String = buildString {
        appendLine("*Order update* | Saayu's Collection")
        appendLine("Order #$orderId")
        appendLine()
        appendLine(if (reason == OUT_OF_STOCK) "Cancelled, out of stock:" else "Please cancel:")
        lines.forEach { appendLine(it) }
        if (credit > 0) {
            appendLine()
            appendLine("Please adjust ${Pricing.rupees(credit)} against our next order.")
        }
    }.trim()
}
