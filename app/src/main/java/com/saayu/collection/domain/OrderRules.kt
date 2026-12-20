package com.saayu.collection.domain

import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.SareeOrder

/** What an order looks like to Saayu right now. Worked out from the order and its payments. */
enum class OrderState(val label: String) {
    UNPAID("Unpaid"),
    PART_PAID("Part paid"),
    TO_SEND("To send"),
    SENT("Sent"),
    SHIPPED("Shipped"),
    DELAYED("Delayed"),
    DELIVERED("Delivered"),
    ISSUE("Issue"),
    CANCELLED("Cancelled"),
}

object OrderRules {
    const val DAY_MS = 24L * 60 * 60 * 1000

    fun received(order: SareeOrder, payments: List<com.saayu.collection.data.Payment>): Int =
        payments.filter { it.orderId == order.id && it.direction == com.saayu.collection.data.PaymentDirection.IN }.sumOf { it.amount }

    fun remaining(total: Int, received: Int): Int = (total - received).coerceAtLeast(0)

    fun isPaidInFull(total: Int, received: Int) = received >= total

    /** The wholesaler message is blocked until the customer has paid in full. */
    fun canSendToWholesaler(order: SareeOrder, received: Int): Boolean =
        order.status == OrderStatus.PLACED && order.issueNote.isBlank() && isPaidInFull(order.sellingPrice, received)

    fun expectedAt(sentAt: Long, deliveryDays: Int): Long = sentAt + deliveryDays * DAY_MS

    fun isOverdue(order: SareeOrder, now: Long): Boolean {
        val due = order.expectedAt ?: return false
        return now > due && order.status in setOf(OrderStatus.SENT_TO_WHOLESALER, OrderStatus.SHIPPED)
    }

    fun state(order: SareeOrder, received: Int, now: Long): OrderState = when {
        order.status == OrderStatus.CANCELLED -> OrderState.CANCELLED
        order.issueNote.isNotBlank() -> OrderState.ISSUE
        order.status == OrderStatus.DELIVERED -> OrderState.DELIVERED
        isOverdue(order, now) -> OrderState.DELAYED
        order.status == OrderStatus.SHIPPED -> OrderState.SHIPPED
        order.status == OrderStatus.SENT_TO_WHOLESALER -> OrderState.SENT
        isPaidInFull(order.sellingPrice, received) -> OrderState.TO_SEND
        received > 0 -> OrderState.PART_PAID
        else -> OrderState.UNPAID
    }

    /** Courier and tracking number are both required to mark an order shipped. */
    fun shippingError(courier: String, tracking: String): String? = when {
        courier.isBlank() -> "Choose the courier"
        tracking.isBlank() -> "Enter the tracking number"
        else -> null
    }

    /** Phone number for a wa.me link: digits only, with India's 91 added to a 10 digit number. */
    fun whatsappNumber(raw: String): String {
        val digits = raw.filter { it.isDigit() }.trimStart('0')
        return if (digits.length == 10) "91$digits" else digits
    }

    fun waLink(number: String, text: String): String =
        "https://wa.me/${whatsappNumber(number)}?text=" + java.net.URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    /** One saree line of an order, as it is written in messages. */
    data class Line(val name: String, val code: String, val color: String, val quantity: Int, val unitWholesalePrice: Int)

    /** Total of unit price times quantity over all lines. */
    fun total(unitPricesAndQuantities: List<Pair<Int, Int>>): Int = unitPricesAndQuantities.sumOf { (price, qty) -> price * qty }

    /** "Silk saree", or "2 sarees (Silk, Cotton)" for an order with several. */
    fun itemsPhrase(names: List<String>): String = when (names.size) {
        0 -> "order"
        1 -> "${names[0]} saree"
        else -> "${names.size} sarees (${names.joinToString(", ")})"
    }

    /** One saree of quantity 1 keeps the short layout the wholesaler already knows; more lines are numbered. */
    fun wholesalerMessage(lines: List<Line>, customerName: String, mobile: String, address: String): String = buildString {
        appendLine("New order from Saayu's Collection")
        appendLine()
        val single = lines.singleOrNull()?.takeIf { it.quantity == 1 }
        if (single != null) {
            appendLine("Saree: ${single.name}")
            if (single.code.isNotBlank()) appendLine("Code: ${single.code}")
            if (single.color.isNotBlank()) appendLine("Color: ${single.color}")
            appendLine("Price: ${Pricing.rupees(single.unitWholesalePrice)}")
        } else {
            lines.forEachIndexed { i, l ->
                appendLine("${i + 1}. ${l.name}")
                if (l.code.isNotBlank()) appendLine("   Code: ${l.code}")
                if (l.color.isNotBlank()) appendLine("   Color: ${l.color}")
                appendLine("   Quantity: ${l.quantity}")
                appendLine("   Price: ${Pricing.rupees(l.unitWholesalePrice)}" + if (l.quantity > 1) " each" else "")
            }
            appendLine()
            appendLine("Total: ${Pricing.rupees(lines.sumOf { it.unitWholesalePrice * it.quantity })}")
        }
        appendLine()
        appendLine("Customer: $customerName")
        if (mobile.isNotBlank()) appendLine("Mobile: $mobile")
        if (address.isNotBlank()) appendLine("Address: $address")
    }.trim()

    fun shippedMessage(customerName: String, items: String, courier: String, tracking: String, expected: String): String =
        "Hi ${customerName.trim().substringBefore(' ')}! Your $items has been shipped by $courier. " +
            "Tracking number: $tracking. Expected delivery by $expected."

    fun reminderMessage(customerName: String, items: String, remaining: Int): String =
        "Hi ${customerName.trim().substringBefore(' ')}! A gentle reminder: ${Pricing.rupees(remaining)} is pending for your $items. " +
            "I will send it to the wholesaler as soon as the payment is received. Thank you!"

    fun address(addr: String, city: String, pincode: String, taluka: String = "", district: String = "", state: String = ""): String =
        listOf(addr, city, taluka, district, state, pincode).filter { it.isNotBlank() }.joinToString(", ")
}
