package com.saayu.collection.domain

object CartRules {
    const val MAX_QUANTITY = 99

    /** Adding the same saree in the same color again raises its quantity. */
    fun mergedQuantity(existing: Int, added: Int): Int = (existing + added).coerceIn(1, MAX_QUANTITY)

    fun clampQuantity(q: Int): Int = q.coerceIn(1, MAX_QUANTITY)

    /** Sarees in one cart must come from one wholesaler. */
    fun sameWholesaler(cartWholesalerId: Long?, sareeWholesalerId: Long): Boolean = cartWholesalerId == null || cartWholesalerId == sareeWholesalerId

    fun total(lines: List<Pair<Int, Int>>): Int = lines.sumOf { (price, qty) -> price * qty }
}
