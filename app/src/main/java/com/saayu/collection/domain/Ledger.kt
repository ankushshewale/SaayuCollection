package com.saayu.collection.domain

import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.SareeOrder

/** What Saayu owes a wholesaler, and which photos may be cleaned. */
object Ledger {
    const val CLEAN_AFTER_DAYS = 30

    /** Rupees still owed to the wholesaler for this order. Nothing is owed until it has been sent. */
    fun owed(order: SareeOrder, paidToWholesaler: Int): Int {
        val sent = order.sentToWholesalerAt != null && order.status != OrderStatus.CANCELLED
        return if (sent) (order.wholesalePrice - paidToWholesaler).coerceAtLeast(0) else 0
    }

    fun cleanCutoff(now: Long): Long = now - CLEAN_AFTER_DAYS * OrderRules.DAY_MS
}
