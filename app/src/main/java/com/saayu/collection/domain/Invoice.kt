package com.saayu.collection.domain

enum class InvoiceStyle(val label: String) {
    SIMPLE("Simple bill"),
    CLASSIC("Classic invoice"),
}

data class InvoiceLine(val name: String, val code: String, val color: String, val quantity: Int, val unitPrice: Int) {
    val total: Int get() = unitPrice * quantity
}

data class InvoicePayment(val date: String, val method: String, val amount: Int)

/** Everything an invoice shows. Only selling prices are here, never the wholesale price. */
data class InvoiceData(
    val number: String,
    val date: String,
    val shopName: String,
    val shopPhone: String,
    val shopAddress: String,
    val customerName: String,
    val customerMobile: String,
    val customerAddress: String,
    val lines: List<InvoiceLine>,
    val payments: List<InvoicePayment>,
    /** Taken off the whole order; 0 shows no discount lines at all. */
    val discount: Int = 0,
) {
    val subtotal: Int get() = lines.sumOf { it.total }
    val total: Int get() = subtotal - discount
    val paid: Int get() = payments.sumOf { it.amount }
    val balance: Int get() = (total - paid).coerceAtLeast(0)
}

object Invoice {
    const val SHOP_NAME = "Saayu's Collection"

    fun number(orderId: Long): String = "SC-" + orderId.toString().padStart(4, '0')

    /** The message sent along with the invoice file. */
    fun caption(d: InvoiceData): String = buildString {
        append("Invoice ${d.number} from ${d.shopName}. Total ${Pricing.rupees(d.total)}")
        if (d.balance > 0) append(", balance due ${Pricing.rupees(d.balance)}") else append(", paid in full")
        append(". Thank you!")
    }
}
