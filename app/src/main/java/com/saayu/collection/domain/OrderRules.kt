package com.saayu.collection.domain

import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.SareeOrder

/** What an order looks like to Saayu right now. Worked out from the order and its payments. */
enum class OrderState(val label: String) {
    /** Not paid in full. New orders are only placed with full payment, so this is rare (an older order, or a raised price). */
    BALANCE_DUE("Balance due"),
    TO_SEND("To send"),
    SENT("Sent"),
    /** The wholesaler said it can ship. Next: pay the wholesaler. */
    CONFIRMED("Confirmed"),
    /** Confirmed and paid to the wholesaler. Waiting for it to ship. */
    READY_TO_SHIP("Paid, waiting to ship"),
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

    fun paidToWholesaler(order: SareeOrder, payments: List<com.saayu.collection.data.Payment>): Int =
        payments.filter { it.orderId == order.id && it.direction == com.saayu.collection.data.PaymentDirection.OUT }.sumOf { it.amount }

    /** Rupees still to pay the wholesaler once it has confirmed. */
    fun wholesalerDue(order: SareeOrder, paidOut: Int): Int = (order.wholesalePrice - paidOut).coerceAtLeast(0)

    fun canConfirm(order: SareeOrder) = order.status == OrderStatus.SENT_TO_WHOLESALER && order.issueNote.isBlank()

    fun canPayWholesaler(order: SareeOrder, paidOut: Int) = order.status == OrderStatus.CONFIRMED && wholesalerDue(order, paidOut) > 0

    /** The order can only be shipped after the wholesaler confirmed and has been paid. */
    fun canShip(order: SareeOrder, paidOut: Int) = order.status == OrderStatus.CONFIRMED && wholesalerDue(order, paidOut) == 0

    /** Prices can be changed until the order ships. */
    fun canEditPrices(order: SareeOrder) = order.status in setOf(OrderStatus.PLACED, OrderStatus.SENT_TO_WHOLESALER, OrderStatus.CONFIRMED) && order.issueNote.isBlank()

    /** The delivery address can be changed until the parcel is shipped. */
    fun canChangeAddress(order: SareeOrder) = order.status !in setOf(OrderStatus.SHIPPED, OrderStatus.DELIVERED, OrderStatus.CANCELLED)

    /** The wholesaler's price is fixed once it has been paid. */
    fun canEditWholesalerPrice(order: SareeOrder, paidOut: Int) =
        canEditPrices(order) && paidOut == 0

    fun state(order: SareeOrder, received: Int, now: Long, paidOut: Int = 0): OrderState = when {
        order.status == OrderStatus.CANCELLED -> OrderState.CANCELLED
        order.issueNote.isNotBlank() -> OrderState.ISSUE
        order.status == OrderStatus.DELIVERED -> OrderState.DELIVERED
        isOverdue(order, now) -> OrderState.DELAYED
        order.status == OrderStatus.SHIPPED -> OrderState.SHIPPED
        order.status == OrderStatus.CONFIRMED -> if (wholesalerDue(order, paidOut) == 0) OrderState.READY_TO_SHIP else OrderState.CONFIRMED
        order.status == OrderStatus.SENT_TO_WHOLESALER -> OrderState.SENT
        isPaidInFull(order.sellingPrice, received) -> OrderState.TO_SEND
        else -> OrderState.BALANCE_DUE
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

    /**
     * The delivery details as labelled lines ("Taluka: Sinnar"). A detail is left out when it is not ticked in [f]
     * or has no value, so there are never empty labels.
     */
    fun deliveryLines(d: Delivery, f: CardFields): List<String> {
        fun labelled(on: Boolean, label: String, value: String) = value.trim().takeIf { on && it.isNotEmpty() }?.let { "$label: $it" }
        return listOfNotNull(
            labelled(f.customerName, "Name", d.name),
            labelled(f.contact, "Mobile", d.mobile),
            labelled(f.address, "Address", d.street),
            labelled(f.taluka, "Taluka", d.taluka),
            labelled(f.district, "District", d.district),
            labelled(f.state, "State", d.state),
            labelled(f.pincode, "Pin code", d.pincode),
        )
    }

    /**
     * The order message for the wholesaler, styled with WhatsApp markup (*bold*) so it reads cleanly in the chat.
     * [myMobile] is Saayu's own number so the wholesaler can call her; it is left out when empty.
     */
    fun wholesalerMessage(
        lines: List<Line>, delivery: Delivery, fields: CardFields = CardFields.ORDER_WHOLESALER, myMobile: String = "",
        heading: String = "*New order* | Saayu's Collection", note: String = "",
    ): String = buildString {
        appendLine(heading)
        if (note.isNotBlank()) appendLine(note)
        if (myMobile.isNotBlank()) appendLine("Saayu's mobile: ${myMobile.trim()}")
        lines.forEachIndexed { i, l ->
            appendLine()
            appendLine(if (lines.size > 1) "*${i + 1}. ${l.name}*" else "*${l.name}*")
            if (l.code.isNotBlank()) appendLine("Code: ${l.code}")
            if (l.color.isNotBlank()) appendLine("Color: ${l.color}")
            appendLine(
                if (l.quantity > 1) "Qty: ${l.quantity} x ${Pricing.rupees(l.unitWholesalePrice)} = ${Pricing.rupees(l.unitWholesalePrice * l.quantity)}"
                else "Qty: 1 | Price: ${Pricing.rupees(l.unitWholesalePrice)}",
            )
        }
        if (lines.size > 1) {
            appendLine()
            appendLine("*Total: ${Pricing.rupees(lines.sumOf { it.unitWholesalePrice * it.quantity })}*")
        }
        val deliver = deliveryLines(delivery, fields)
        if (deliver.isNotEmpty()) {
            appendLine()
            appendLine("*Deliver to*")
            deliver.forEach { appendLine(it) }
        }
    }.trim()

    /** The same order again, as a reminder to ship it. [sentOn] is the day it was first sent, such as "12 Dec". */
    fun wholesalerReminder(
        lines: List<Line>, delivery: Delivery, fields: CardFields = CardFields.ORDER_WHOLESALER, myMobile: String = "", sentOn: String?,
    ): String = wholesalerMessage(
        lines, delivery, fields, myMobile,
        heading = "*Reminder: please ship this order* | Saayu's Collection",
        note = (if (sentOn != null) "Sent to you on $sentOn. " else "") + "Please ship it soon and share the courier and tracking number.",
    )

    fun shippedMessage(customerName: String, items: String, courier: String, tracking: String, expected: String): String =
        "Hi ${customerName.trim().substringBefore(' ')}! Your $items has been shipped by $courier. " +
            "Tracking number: $tracking. Expected delivery by $expected."

    fun reminderMessage(customerName: String, items: String, remaining: Int): String =
        "Hi ${customerName.trim().substringBefore(' ')}! A gentle reminder: ${Pricing.rupees(remaining)} is pending for your $items. " +
            "I will send it to the wholesaler as soon as the payment is received. Thank you!"

    fun address(addr: String, city: String, pincode: String, taluka: String = "", district: String = "", state: String = ""): String =
        listOf(addr, city, taluka, district, state, pincode).filter { it.isNotBlank() }.joinToString(", ")
}
