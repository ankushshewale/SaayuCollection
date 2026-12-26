package com.saayu.collection.domain.share

import com.saayu.collection.domain.CustomerMessage

/** One detail a message can be given: how it is named in the picker, what it looks like and when it shows. */
data class MessageField(val token: String, val name: String, val example: String, val condition: String = "")

/** The picker's list for every editor, the same on the phone and the laptop. Nothing here is compulsory. */
object MessageFields {
    const val HELP = "Need something else? Type it as plain words. A new detail from app data needs an app update: " +
        "ask with the message name, an example and where it comes from."
    const val TICKS = "Some lines need a tick when sending."

    private val all: Map<String, MessageField> = listOf(
        MessageField("first_name", "Customer first name", "Asha"),
        MessageField("customer", "Customer full name", "Asha Demo"),
        MessageField("greeting", "Greeting with name", "Hi Asha!"),
        MessageField("order_no", "Order number", "52"),
        MessageField("sarees", "Saree descriptions", "Price message filled in for each saree", "Color and quantity need a tick when sending"),
        MessageField("deliver_to", "Delivery address block", "Deliver to, Asha Demo, 12 Demo Lane", "Follows the delivery ticks"),
        MessageField("price_summary", "Price summary with discount", "Total \u20B93,900, Discount \u20B9150, To pay \u20B93,750", "Only with a discount"),
        MessageField("terms", "Terms and conditions", "Your saved terms", "Nothing if no terms are saved"),
        MessageField("total", "Order total", "\u20B93,750"),
        MessageField("discount", "Discount", "\u20B9150", "Only with a discount"),
        MessageField("items", "Sarees ordered", "Demo Paithani \u00D72, Demo Cotton Jari"),
        MessageField("balance", "Balance due", "\u20B92,100"),
        MessageField("received", "Amount received so far", "\u20B91,650"),
        MessageField("next_step", "What happens next", "I will place your order as soon as the payment is received."),
        MessageField("amount", "This payment or refund", "\u20B91,650"),
        MessageField("method", "Payment method", "UPI"),
        MessageField("date", "Payment or refund date", "26 Dec 2026"),
        MessageField("after_discount", "Discount note", "(after \u20B9150 off)", "Only with a discount"),
        MessageField("shipped_sentence", "Shipped sentence", "Your 3 sarees have been shipped by India Post."),
        MessageField("courier", "Courier", "India Post"),
        MessageField("tracking", "Tracking number", "XX000000000IN", "Tracking number tick"),
        MessageField("expected", "Expected delivery", "3 Jan 2027", "Expected date tick"),
        MessageField("tracking_link", "Tracking link block", "Track here, with the link", "Link tick, and the courier has a page"),
        MessageField("advance", "Money held for customer", "\u20B9900"),
        MessageField("what_happened", "What happened", "is out of stock and has been cancelled"),
        MessageField("held_sentence", "Held money sentence", "We are holding \u20B9900 for you, to use on another saree.", "Only if money is held"),
        MessageField("invoice_no", "Invoice number", "SC-0052"),
        MessageField("shop", "Shop name", "Saayu\u2019s Collection"),
        MessageField("amounts", "Total and payment line", "Total \u20B93,900, balance due \u20B92,250.", "Follows the invoice ticks"),
        MessageField("paid_line", "Balance or paid line", "Balance due \u20B92,250", "Paid line tick"),
        MessageField("items_with_cost", "Sarees with supplier cost", "Demo Paithani, Color: Wine, Qty: 2, \u20B91,200", "Code and cost have ticks"),
        MessageField("delivery_details", "Delivery address block", "Deliver to, Asha Demo, 12 Demo Lane", "Delivery ticks"),
        MessageField("my_mobile", "Saayu\u2019s mobile", "90000 00000", "Only if saved and ticked"),
        MessageField("sent_line", "Sent-on sentence", "Sent to you on 26 Dec 2026."),
        MessageField("sent_date", "Date sent to supplier", "26 Dec 2026"),
        MessageField("issue", "Problem reported", "A stain on one saree"),
        MessageField("video_line", "Unboxing video line", "I will share the unboxing video.", "Video tick"),
        MessageField("credit_sentence", "Credit sentence", "Please adjust \u20B9750 against our next order.", "Only with credit"),
        MessageField("name", "Saree name", "Soft Georgette saree"),
        MessageField("code", "Saree code", "AB1234"),
        MessageField("price", "Selling price", "\u20B9950"),
        MessageField("colors", "Colors", "Navy Blue"),
        MessageField("details", "Saree details, price lines removed", "Pure georgette, With blouse piece"),
    ).associateBy { it.token }

    /** Details a message has a tick for that starts switched off. */
    private val offAtFirst: Map<Pair<MessageKind, String>, String> = buildMap {
        listOf("total", "received").forEach { put(MessageKind.PAYMENT_REMINDER to it, "Needs the \u201CTotal and received\u201D tick (off at first)") }
        listOf("items", "total", "balance").forEach { put(MessageKind.ORDER_CARDS to it, "Needs its tick when sending (off at first)") }
    }

    fun of(token: String): MessageField = all.getValue(token)

    fun list(kind: MessageKind): List<MessageField> = kind.placeholders.map { token ->
        val field = of(token)
        offAtFirst[kind to token]?.let { field.copy(condition = it) } ?: field
    }

    fun price(): List<MessageField> = CustomerMessage.placeholders.map { of(it) }
}
