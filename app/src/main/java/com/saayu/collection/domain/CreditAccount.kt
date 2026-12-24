package com.saayu.collection.domain

import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.PayMethod
import com.saayu.collection.data.Payment
import com.saayu.collection.data.PaymentDirection
import com.saayu.collection.data.PaymentKind
import com.saayu.collection.data.SareeOrder

/** One cancelled order the wholesaler holds, or held, your money on. */
data class CreditSource(val order: SareeOrder, val credit: Int, val used: Int, val refunded: Int) {
    val remaining: Int get() = (credit - used - refunded).coerceAtLeast(0)
    val settled: Boolean get() = remaining == 0
}

enum class CreditEventKind { ARRIVED, USED, REFUNDED }

/** One line of the credit history. [change] is signed; [held] is the credit with this wholesaler after it. */
data class CreditEvent(
    val kind: CreditEventKind,
    val source: SareeOrder,
    /** The order the credit was used on. */
    val usedOn: Long = 0,
    /** Null for an old cancellation that has no recorded date. */
    val date: Long?,
    val change: Int,
    val held: Int = 0,
    val method: PayMethod? = null,
    val note: String = "",
)

data class CreditAccount(
    val outstanding: List<CreditSource> = emptyList(),
    val settled: List<CreditSource> = emptyList(),
    /** Newest first. */
    val history: List<CreditEvent> = emptyList(),
    /** Old cancelled orders with money you paid that nobody has looked at yet. Not counted. */
    val toReview: List<SareeOrder> = emptyList(),
) {
    val total: Int get() = outstanding.sumOf { it.remaining }
}

/**
 * A wholesaler's credit, worked out from the payment rows; nothing is stored. It counts exactly what
 * [Money.held] counts. Money that only moved between an order and the part cancelled out of it (or back, on an
 * undo) is the same money changing place, so it is neither credit nor use.
 */
object CreditAccounts {

    fun of(orders: List<SareeOrder>, payments: List<Payment>, wholesalerOfSaree: Map<Long, Long>, wholesalerId: Long): CreditAccount {
        val byId = orders.associateBy { it.id }
        val out = payments.filter { it.direction == PaymentDirection.OUT }.groupBy { it.orderId }
        val cancelled = orders.filter { it.status == OrderStatus.CANCELLED && wholesalerOfSaree[it.sareeId] == wholesalerId }.sortedBy { it.id }

        val sources = mutableListOf<CreditSource>()
        val events = mutableListOf<Pair<Long, CreditEvent>>() // sort time to event
        cancelled.filter { it.moneyReviewedAt != null && it.undoneAt == null }.forEach { o ->
            var credit = 0
            var used = 0
            var refunded = 0
            val spent = mutableListOf<Payment>()
            out[o.id].orEmpty().forEach { p ->
                when {
                    p.kind == PaymentKind.REFUND -> { refunded -= p.amount; spent += p }
                    // Between this order and a part cancelled out of it.
                    p.kind == PaymentKind.TRANSFER && byId[p.linkedOrderId]?.splitFromOrderId == o.id -> credit += p.amount
                    p.amount < 0 -> { used -= p.amount; spent += p }
                    else -> credit += p.amount
                }
            }
            if (credit <= 0) return@forEach
            sources += CreditSource(o, credit, used, refunded)
            val arrived = o.cancelledAt ?: Long.MIN_VALUE
            events += arrived to CreditEvent(CreditEventKind.ARRIVED, o, date = o.cancelledAt, change = credit)
            // Never before the credit it comes out of, even if a refund was dated earlier.
            spent.forEach { p ->
                val kind = if (p.kind == PaymentKind.REFUND) CreditEventKind.REFUNDED else CreditEventKind.USED
                events += maxOf(p.paidAt, arrived) to CreditEvent(
                    kind, o, usedOn = if (kind == CreditEventKind.USED) p.linkedOrderId else 0, date = p.paidAt,
                    change = p.amount,
                    method = if (kind == CreditEventKind.REFUNDED) p.method else null, note = p.note,
                )
            }
        }
        var held = 0
        val history = events.sortedWith(compareBy({ it.first }, { it.second.kind != CreditEventKind.ARRIVED }, { it.second.source.id }))
            .map { (_, e) -> held += e.change; e.copy(held = held) }
            .asReversed()
        val (settled, outstanding) = sources.partition { it.settled }
        return CreditAccount(
            outstanding, settled.asReversed(), history,
            cancelled.filter { Money.needsReview(it, out[it.id].orEmpty()) && Money.sum(out[it.id].orEmpty(), it.id, PaymentDirection.OUT) != 0 },
        )
    }
}
