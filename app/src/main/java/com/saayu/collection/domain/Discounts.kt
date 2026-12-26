package com.saayu.collection.domain

/** A discount on a whole order, typed in rupees or as a percentage. Catalogue prices and supplier costs are never touched. */
data class DiscountInput(val amount: Int, val percent: Int = 0, val belowCostOk: Boolean = false) {
    /** The rupees taken off [original]. A percentage is rounded to whole rupees. */
    fun rupees(original: Int): Int = if (percent > 0) ((original.toLong() * percent + 50) / 100).toInt() else amount
}

object Discounts {
    /** Why this discount cannot be given on an order of [original] costing [cost], or null. */
    fun problem(input: DiscountInput, original: Int, cost: Int): String? {
        val off = input.rupees(original)
        return when {
            input.amount < 0 || input.percent < 0 || input.percent > 99 -> "Enter a discount below the order total"
            off == 0 -> null
            off >= original -> "Enter less than the order total of ${Pricing.rupees(original)}"
            original - off < cost && !input.belowCostOk -> "This is below your cost of ${Pricing.rupees(cost)}. Confirm to continue."
            else -> null
        }
    }

    /**
     * Each line's share of [discount] by its value: rounded down, then the rupees left go to the largest remainders
     * (the first line on a tie). The shares always add up to the discount.
     */
    fun shares(lines: List<Int>, discount: Int): List<Int> {
        val total = lines.sumOf { it.toLong() }
        if (discount <= 0 || total <= 0) return lines.map { 0 }
        val out = lines.map { (it * discount.toLong() / total).toInt() }.toMutableList()
        lines.indices.sortedByDescending { lines[it] * discount.toLong() % total }
            .take(discount - out.sum()).forEach { out[it]++ }
        return out
    }

    /** What goes with [taken] of a line's [quantity] units: each takes the same share, and the last one left holds the odd rupees. */
    fun moved(lineDiscount: Int, quantity: Int, taken: Int): Int = if (taken >= quantity) lineDiscount else lineDiscount / quantity * taken
}
