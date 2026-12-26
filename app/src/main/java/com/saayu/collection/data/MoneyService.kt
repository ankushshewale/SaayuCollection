package com.saayu.collection.data

import androidx.room.withTransaction
import com.saayu.collection.domain.Discounts
import com.saayu.collection.domain.Money
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.MoneyToSettle
import com.saayu.collection.domain.MoveRange
import com.saayu.collection.domain.Pricing

/** A cancelled order that still holds money which can be used elsewhere. */
data class MoneySource(val orderId: Long, val sareeName: String, val customerName: String, val cancelledAt: Long?, val available: Int)

/** What cancelling some units of an order would do, shown before anything is saved. */
data class SplitPlan(
    val removedSelling: Int, val removedCost: Int, val newSelling: Int, val newCost: Int, val paid: Int, val paidOut: Int,
    val customer: MoveRange, val wholesaler: MoveRange, val whole: Boolean, val snapshot: String,
)

/**
 * [units] maps an order line to how many of it are unavailable. The two money figures are only needed when the
 * order is part paid and the amount is not fixed. [expected] is the snapshot the person was looking at.
 */
data class CancelUnits(
    val orderId: Long, val units: Map<Long, Int>, val reason: String, val expected: String,
    val customerMoney: Int? = null, val wholesalerMoney: Int? = null,
)

/** The answer for one side of an old cancelled order. */
sealed interface ReviewAnswer {
    data object Held : ReviewAnswer
    data object Later : ReviewAnswer
    data class Refunded(val amount: Int, val method: PayMethod, val paidAt: Long = System.currentTimeMillis(), val note: String = "") : ReviewAnswer
}

/** The money side of one order, for its page on the phone and the laptop. */
data class OrderMoney(
    val advance: Int = 0,
    val credit: Int = 0,
    val needsReview: Boolean = false,
    /** Paid beyond the total on a live order. */
    val overpaid: Int = 0,
    /** Cancelled orders taken out of this one. */
    val parts: List<SareeOrder> = emptyList(),
    /** The order this cancelled one was taken out of. */
    val original: SareeOrder? = null,
    /** Why a partial cancellation cannot be undone; null when it can. */
    val undoBlocker: String? = null,
    val archiveBlocker: String? = null,
    val history: List<Payment> = emptyList(),
    /** What was kept from this order for later, and what became of it. */
    val holds: List<AdvanceHold> = emptyList(),
    /** Orders this one is a replacement for, and orders that replaced it, with the money moved. */
    val replaces: List<com.saayu.collection.domain.Money.Reuse> = emptyList(),
    val replacedBy: List<com.saayu.collection.domain.Money.Reuse> = emptyList(),
) {
    companion object {
        fun of(orderId: Long, orders: List<SareeOrder>, payments: List<Payment>, holds: List<AdvanceHold>): OrderMoney {
            val o = orders.firstOrNull { it.id == orderId } ?: return OrderMoney()
            val mine = payments.filter { it.orderId == orderId }.sortedWith(compareBy({ it.paidAt }, { it.id }))
            val cancelled = o.status == OrderStatus.CANCELLED
            val original = orders.firstOrNull { it.id == o.splitFromOrderId }
            val advance = Money.held(o, mine, PaymentDirection.IN, holds)
            val credit = Money.held(o, mine, PaymentDirection.OUT, holds)
            val review = Money.needsReview(o, mine)
            return OrderMoney(
                advance = advance, credit = credit, needsReview = review,
                overpaid = if (cancelled) 0 else (OrderRules.received(o, mine, holds) - o.sellingPrice).coerceAtLeast(0),
                holds = holds.filter { it.orderId == orderId },
                parts = orders.filter { it.splitFromOrderId == orderId }.sortedBy { it.id },
                original = original,
                undoBlocker = if (o.splitFromOrderId == 0L) null else Money.undoBlocker(o, original, mine),
                archiveBlocker = when {
                    !cancelled || o.archivedAt != null -> null
                    review -> "Review its payments first"
                    advance > 0 || credit > 0 -> "Settle " + listOfNotNull(
                        "${Pricing.rupees(advance)} advance".takeIf { advance > 0 }, "${Pricing.rupees(credit)} credit".takeIf { credit > 0 },
                    ).joinToString(" and ") + " first"
                    else -> null
                },
                history = mine,
                replaces = Money.reuse(o, orders, mine, incoming = true),
                replacedBy = Money.reuse(o, orders, mine, incoming = false),
            )
        }
    }
}

/** Everything that moves money because of a cancellation. The phone and the laptop view both call this. */
class MoneyService(private val db: AppDatabase) {
    private val orders = db.orderDao()
    private val items = db.orderItemDao()
    private val payments = db.paymentDao()
    private val sarees = db.sareeDao()

    private val changed = OrderResult.Invalid("This order has changed. Reload and try again.")
    private fun rupees(n: Int) = Pricing.rupees(n)

    suspend fun wholesalerOf(order: SareeOrder): Long = sarees.get(order.sareeId)?.wholesalerId ?: 0

    private val holds = db.holdDao()

    suspend fun toSettle(wholesalerId: Long = 0): MoneyToSettle =
        Money.toSettle(orders.getAll(), payments.getAll(), sarees.getAll(0).associate { it.id to it.wholesalerId }, wholesalerId, holds.getAll())

    /** The customer money counting towards an order now. */
    suspend fun applied(orderId: Long): Int =
        orders.get(orderId)?.let { OrderRules.received(it, payments.forOrder(orderId), holds.forOrder(orderId)) } ?: 0

    private suspend fun sources(list: List<com.saayu.collection.domain.Balance>): List<MoneySource> = list.map { b ->
        MoneySource(
            b.order.id, sarees.get(b.order.sareeId)?.name.orEmpty(), db.customerDao().get(b.order.customerId)?.name.orEmpty(),
            b.order.cancelledAt, b.amount,
        )
    }

    /** Money held for this customer; usable on an order from any wholesaler. */
    suspend fun advanceSources(customerId: Long): List<MoneySource> = sources(toSettle().advances.filter { it.order.customerId == customerId })

    /** Money this wholesaler holds; usable on any customer's order from the same wholesaler. */
    suspend fun creditSources(wholesalerId: Long): List<MoneySource> = sources(toSettle(wholesalerId).credits)

    // ------------------------------------------------------------------ using a balance

    private suspend fun held(orderId: Long, direction: PaymentDirection): Int =
        orders.get(orderId)?.let { Money.held(it, payments.forOrder(orderId), direction, holds.forOrder(orderId)) } ?: 0

    private suspend fun check(use: Map<Long, Int>, direction: PaymentDirection, owns: suspend (SareeOrder) -> Boolean): String? {
        for ((source, amount) in use) {
            val o = orders.get(source)
            if (amount <= 0) return "Enter the amount to use"
            if (o == null || !owns(o)) return "That money cannot be used here"
            val left = held(source, direction)
            if (amount > left) return "Only ${rupees(left)} is left on order #$source. Check the amount and try again."
        }
        return null
    }

    /** Null when every amount can be taken. Writes nothing. */
    suspend fun checkAdvance(customerId: Long, use: Map<Long, Int>): String? =
        check(use, PaymentDirection.IN) { it.customerId == customerId }

    suspend fun checkCredit(wholesalerId: Long, use: Map<Long, Int>): String? =
        check(use, PaymentDirection.OUT) { wholesalerOf(it) == wholesalerId }

    /** A pair of rows that cancel out: nothing is received or paid. Call inside a transaction. */
    suspend fun transfer(from: Long, to: Long, direction: PaymentDirection, amount: Int, now: Long = System.currentTimeMillis()) {
        if (amount <= 0) return
        payments.insert(Payment(orderId = from, direction = direction, amount = -amount, paidAt = now, kind = PaymentKind.TRANSFER, linkedOrderId = to))
        payments.insert(Payment(orderId = to, direction = direction, amount = amount, paidAt = now, kind = PaymentKind.TRANSFER, linkedOrderId = from))
    }

    /** Moves customer money to another order. Kept money of a live order is no longer held once used. */
    suspend fun useAdvance(from: Long, to: Long, amount: Int, now: Long = System.currentTimeMillis()) {
        if (amount <= 0) return
        if (orders.get(from)?.status != OrderStatus.CANCELLED) holds.insert(AdvanceHold(orderId = from, amount = -amount, kind = HoldKind.USED, at = now))
        transfer(from, to, PaymentDirection.IN, amount, now)
    }

    /**
     * Keeps part of what a live order was paid beyond its total for a later order, as the customer agreed. No money
     * moves. [expected] is the excess the person was shown, so a double tap cannot keep it twice.
     */
    suspend fun keep(orderId: Long, amount: Int, expected: Int): OrderResult =
        refund({ overpaid(orderId) }, amount, expected) { holds.insert(AdvanceHold(orderId = orderId, amount = amount, kind = HoldKind.KEPT)) }

    // ------------------------------------------------------------------ cancelling

    /** Cancels the whole order. Its payments stay on it, as advance and credit. */
    suspend fun cancel(id: Long, reason: String): OrderResult = db.withTransaction {
        val o = orders.get(id) ?: return@withTransaction OrderResult.Invalid("Order not found")
        if (o.status in setOf(OrderStatus.SHIPPED, OrderStatus.DELIVERED, OrderStatus.CANCELLED)) return@withTransaction changed
        if (reason.isBlank()) return@withTransaction OrderResult.Invalid("Choose why it is cancelled")
        val now = System.currentTimeMillis()
        orders.update(o.copy(status = OrderStatus.CANCELLED, cancelReason = reason.trim(), cancelledAt = now, moneyReviewedAt = now))
        OrderResult.Ok()
    }

    private fun canSplit(o: SareeOrder) =
        o.status in setOf(OrderStatus.PLACED, OrderStatus.SENT_TO_WHOLESALER, OrderStatus.CONFIRMED) && o.issueNote.isBlank()

    /** Null when the order cannot lose units, or the choice makes no sense. */
    suspend fun plan(orderId: Long, units: Map<Long, Int>): SplitPlan? {
        val o = orders.get(orderId) ?: return null
        if (!canSplit(o)) return null
        val lines = items.getForOrder(orderId)
        val chosen = units.filterValues { it > 0 }
        if (chosen.isEmpty() || chosen.any { (id, n) -> n > (lines.firstOrNull { it.id == id }?.quantity ?: 0) }) return null
        val pays = payments.forOrder(orderId)
        val kept = holds.forOrder(orderId)
        // Money being kept for later stays on the order: only what counts towards it can move with the sarees.
        val paid = OrderRules.received(o, pays, kept)
        val paidOut = Money.sum(pays, orderId, PaymentDirection.OUT)
        val sell = lines.sumOf { (chosen[it.id] ?: 0) * it.unitPrice - Discounts.moved(it.discount, it.quantity, chosen[it.id] ?: 0) }
        val cost = lines.sumOf { (chosen[it.id] ?: 0) * it.unitWholesalePrice }
        return SplitPlan(
            sell, cost, o.sellingPrice - sell, o.wholesalePrice - cost, paid, paidOut,
            Money.moveRange(o.sellingPrice, paid, sell), Money.moveRange(o.wholesalePrice, paidOut, cost),
            whole = lines.all { (chosen[it.id] ?: 0) == it.quantity }, snapshot = Money.snapshot(o, lines, pays) + "|" + Money.heldAside(orderId, kept),
        )
    }

    /**
     * Takes the unavailable units into a new cancelled order with their share of the money, all or nothing.
     * The original keeps its number, status, address and dates. Every unit chosen is an ordinary cancellation.
     * The result carries the id of the cancelled order.
     */
    suspend fun cancelUnits(r: CancelUnits): OrderResult = db.withTransaction {
        val o = orders.get(r.orderId) ?: return@withTransaction OrderResult.Invalid("Order not found")
        val p = plan(r.orderId, r.units) ?: return@withTransaction changed
        if (p.snapshot != r.expected) return@withTransaction changed
        if (p.whole) {
            return@withTransaction when (val c = cancel(o.id, r.reason)) {
                is OrderResult.Ok -> OrderResult.Ok(listOf(o.id))
                else -> c
            }
        }
        if (r.reason.isBlank()) return@withTransaction OrderResult.Invalid("Choose why it is cancelled")
        fun move(range: MoveRange, typed: Int?): Int? = if (range.fixed) range.min else typed?.takeIf { it in range.min..range.max }
        val customerMoney = move(p.customer, r.customerMoney)
            ?: return@withTransaction OrderResult.Invalid("Enter how much of the customer's money goes with these sarees, from ${rupees(p.customer.min)} to ${rupees(p.customer.max)}")
        val wholesalerMoney = move(p.wholesaler, r.wholesalerMoney)
            ?: return@withTransaction OrderResult.Invalid("Enter how much of your payment goes with these sarees, from ${rupees(p.wholesaler.min)} to ${rupees(p.wholesaler.max)}")

        val now = System.currentTimeMillis()
        val lines = items.getForOrder(o.id)
        val taken = lines.mapNotNull { i -> (r.units[i.id] ?: 0).takeIf { it > 0 }?.let { i to it } }
        val first = taken.first().first
        val partId = orders.insert(
            o.copy(
                id = 0, sareeId = first.sareeId, colorName = first.colorName, sellingPrice = p.removedSelling, wholesalePrice = p.removedCost,
                status = OrderStatus.CANCELLED, courier = "", trackingNumber = "", shippedAt = null, deliveredAt = null, expectedAt = null,
                issueNote = "", archivedAt = null, cancelReason = r.reason.trim(), cancelledAt = now, splitFromOrderId = o.id,
                undoneAt = null, moneyReviewedAt = now, discountPercent = 0,
            ),
        )
        taken.forEach { (line, n) ->
            val off = Discounts.moved(line.discount, line.quantity, n)
            items.insert(line.copy(id = 0, orderId = partId, quantity = n, discount = off))
            if (n == line.quantity) items.delete(line) else items.update(line.copy(quantity = line.quantity - n, discount = line.discount - off))
        }
        retotal(o.copy(discountPercent = 0))
        transfer(o.id, partId, PaymentDirection.IN, customerMoney, now)
        transfer(o.id, partId, PaymentDirection.OUT, wholesalerMoney, now)
        OrderResult.Ok(listOf(partId))
    }

    /** The order's totals and first saree, from the lines it has now. */
    private suspend fun retotal(o: SareeOrder) {
        val left = items.getForOrder(o.id)
        orders.update(
            o.copy(
                sareeId = left.first().sareeId, colorName = left.first().colorName,
                sellingPrice = left.sumOf { it.unitPrice * it.quantity - it.discount }, wholesalePrice = left.sumOf { it.unitWholesalePrice * it.quantity },
            ),
        )
    }

    /** Puts a partly cancelled order's sarees and money back. The cancelled part stays as a record. */
    suspend fun undo(partId: Long): OrderResult = db.withTransaction {
        val part = orders.get(partId) ?: return@withTransaction OrderResult.Invalid("Order not found")
        val original = orders.get(part.splitFromOrderId)
        val pays = payments.forOrder(partId)
        Money.undoBlocker(part, original, pays)?.let { return@withTransaction OrderResult.Invalid(it) }
        val o = original!!
        val now = System.currentTimeMillis()
        val mine = items.getForOrder(o.id)
        items.getForOrder(partId).forEach { line ->
            val same = mine.firstOrNull {
                it.sareeId == line.sareeId && it.colorName == line.colorName && it.photoPath == line.photoPath && it.unitPrice == line.unitPrice && it.unitWholesalePrice == line.unitWholesalePrice
            }
            if (same != null) items.update(same.copy(quantity = same.quantity + line.quantity, discount = same.discount + line.discount)) else items.insert(line.copy(id = 0, orderId = o.id))
        }
        retotal(o)
        transfer(partId, o.id, PaymentDirection.IN, Money.sum(pays, partId, PaymentDirection.IN), now)
        transfer(partId, o.id, PaymentDirection.OUT, Money.sum(pays, partId, PaymentDirection.OUT), now)
        orders.update(part.copy(undoneAt = now))
        OrderResult.Ok(listOf(o.id))
    }

    // ------------------------------------------------------------------ refunds

    private suspend fun refundRow(orderId: Long, direction: PaymentDirection, amount: Int, method: PayMethod, paidAt: Long, note: String) {
        payments.insert(Payment(orderId = orderId, direction = direction, amount = -amount, method = method, paidAt = paidAt, note = note.trim(), kind = PaymentKind.REFUND))
    }

    /** [expected] is the balance the person was shown, so a double tap or an old page cannot refund twice. */
    private suspend fun refund(limit: suspend () -> Int, amount: Int, expected: Int, write: suspend () -> Unit): OrderResult = db.withTransaction {
        val left = limit()
        when {
            left != expected -> changed
            amount <= 0 -> OrderResult.Invalid("Enter the amount refunded")
            amount > left -> OrderResult.Invalid("That is more than the ${rupees(left)} there is")
            else -> { write(); OrderResult.Ok() }
        }
    }

    /** Money sent back to the customer from a cancelled order. */
    suspend fun refundAdvance(orderId: Long, amount: Int, expected: Int, method: PayMethod, note: String = "", paidAt: Long = System.currentTimeMillis()) =
        refund({ held(orderId, PaymentDirection.IN) }, amount, expected) {
            if (orders.get(orderId)?.status != OrderStatus.CANCELLED) holds.insert(AdvanceHold(orderId = orderId, amount = -amount, kind = HoldKind.REFUNDED, at = paidAt))
            refundRow(orderId, PaymentDirection.IN, amount, method, paidAt, note)
        }

    /** Money the wholesaler really sent back. */
    suspend fun refundCredit(orderId: Long, amount: Int, expected: Int, method: PayMethod, note: String = "", paidAt: Long = System.currentTimeMillis()) =
        refund({ held(orderId, PaymentDirection.OUT) }, amount, expected) { refundRow(orderId, PaymentDirection.OUT, amount, method, paidAt, note) }

    /** What a live order was paid beyond its total, after its price was lowered. */
    suspend fun overpaid(orderId: Long): Int {
        val o = orders.get(orderId)?.takeIf { it.status != OrderStatus.CANCELLED } ?: return 0
        return (applied(o.id) - o.sellingPrice).coerceAtLeast(0)
    }

    suspend fun refundOverpaid(orderId: Long, amount: Int, expected: Int, method: PayMethod, note: String = "", paidAt: Long = System.currentTimeMillis()) =
        refund({ overpaid(orderId) }, amount, expected) { refundRow(orderId, PaymentDirection.IN, amount, method, paidAt, note) }

    // ------------------------------------------------------------------ the one-time review

    /**
     * Records what really happened to the money of an order cancelled before this was tracked. Nothing is
     * assumed: its money counts only once both sides have a final answer.
     */
    suspend fun review(orderId: Long, customer: ReviewAnswer?, wholesaler: ReviewAnswer?): OrderResult = db.withTransaction {
        val o = orders.get(orderId)?.takeIf { it.status == OrderStatus.CANCELLED && it.moneyReviewedAt == null }
            ?: return@withTransaction changed
        val pays = payments.forOrder(orderId)
        val sides = listOf(PaymentDirection.IN to customer, PaymentDirection.OUT to wholesaler)
        // Everything is checked before anything is written.
        for ((direction, answer) in sides) {
            val there = Money.sum(pays, orderId, direction)
            if (there > 0 && answer == null) return@withTransaction OrderResult.Invalid("Answer both sides")
            if (answer is ReviewAnswer.Refunded && answer.amount !in 1..there.coerceAtLeast(0)) {
                return@withTransaction OrderResult.Invalid("Enter a refunded amount up to ${rupees(there.coerceAtLeast(0))}")
            }
        }
        var final = true
        for ((direction, answer) in sides) {
            if (Money.sum(pays, orderId, direction) <= 0) continue
            when (answer) {
                is ReviewAnswer.Refunded -> refundRow(orderId, direction, answer.amount, answer.method, answer.paidAt, answer.note)
                ReviewAnswer.Held -> Unit
                else -> final = false
            }
        }
        if (final) orders.update(o.copy(moneyReviewedAt = System.currentTimeMillis()))
        OrderResult.Ok()
    }

    /** Why a cancelled order cannot be archived yet, or null. */
    suspend fun archiveBlocker(o: SareeOrder): String? {
        val pays = payments.forOrder(o.id)
        return when {
            Money.needsReview(o, pays) -> "Review its payments first"
            Money.held(o, pays, PaymentDirection.IN, emptyList()) > 0 || Money.held(o, pays, PaymentDirection.OUT, emptyList()) > 0 ->
                "It still holds money. Use or refund it first."
            else -> null
        }
    }
}
