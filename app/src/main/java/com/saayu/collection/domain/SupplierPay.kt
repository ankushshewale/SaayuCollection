package com.saayu.collection.domain

import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.SareeOrder

/** Why money owed to a supplier cannot be paid yet. */
enum class PayBlock(val reason: String) {
    AWAITING_CONFIRMATION("Waiting for supplier confirmation"),
    AWAITING_CUSTOMER("Waiting for customer payment"),
    NEEDS_REVIEW("Needs review"),
}

/** [due] is owed to the supplier; [payable] of it may be paid now; [block] says why the rest may not. */
data class PayState(val due: Int, val payable: Int, val block: PayBlock? = null)

/** What the supplier is owed, adding up: due = awaiting confirmation + awaiting customer + needs review + payable. */
data class PayTotals(val owed: Int = 0, val confirmation: Int = 0, val customer: Int = 0, val review: Int = 0, val payable: Int = 0) {
    /** Why Pay supplier is switched off, or null when something is payable. */
    val reason: String? get() = when {
        payable > 0 -> null
        owed == 0 -> "No amount due"
        confirmation > 0 -> PayBlock.AWAITING_CONFIRMATION.reason
        customer > 0 -> PayBlock.AWAITING_CUSTOMER.reason
        else -> PayBlock.NEEDS_REVIEW.reason
    }

    operator fun plus(o: PayTotals) = PayTotals(owed + o.owed, confirmation + o.confirmation, customer + o.customer, review + o.review, payable + o.payable)

    companion object {
        fun of(states: Collection<PayState>): PayTotals {
            fun blocked(b: PayBlock) = states.filter { it.block == b }.sumOf { it.due }
            // What a listed older order owes beyond its listed amount needs a look.
            val over = states.filter { it.block == null }.sumOf { it.due - it.payable }
            return PayTotals(states.sumOf { it.due }, blocked(PayBlock.AWAITING_CONFIRMATION), blocked(PayBlock.AWAITING_CUSTOMER), blocked(PayBlock.NEEDS_REVIEW) + over, states.sumOf { it.payable })
        }
    }
}

/** The one supplier payment rule, for every screen, both platforms and the saves themselves. */
object SupplierPay {
    /** The entry in app_text listing orders already shipped with money owed when the rule arrived. */
    const val LEGACY_KEY = "supplier_legacy"

    fun legacy(stored: String?): Map<Long, Int> = stored.orEmpty().split(',').mapNotNull { e ->
        val id = e.substringBefore(':').toLongOrNull()
        val due = e.substringAfter(':', "").toIntOrNull()
        if (id == null || due == null) null else id to due
    }.toMap()

    /** [applied] is the customer money counting towards the order now; held advance does not count. */
    fun of(order: SareeOrder, paidOut: Int, applied: Int, legacy: Map<Long, Int>): PayState {
        val due = Ledger.owed(order, paidOut)
        if (due == 0) return PayState(0, 0)
        val left = order.status == OrderStatus.SHIPPED || order.status == OrderStatus.DELIVERED
        val listed = legacy[order.id]
        return when {
            left && listed != null -> PayState(due, minOf(due, listed))
            left -> PayState(due, 0, PayBlock.NEEDS_REVIEW)
            order.status != OrderStatus.CONFIRMED -> PayState(due, 0, PayBlock.AWAITING_CONFIRMATION)
            applied < order.sellingPrice -> PayState(due, 0, PayBlock.AWAITING_CUSTOMER)
            else -> PayState(due, due)
        }
    }
}
