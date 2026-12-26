package com.saayu.collection.domain.share

import com.saayu.collection.domain.CardFields
import com.saayu.collection.domain.CustomerMessage
import com.saayu.collection.domain.Delivery

/** Who a message or status post is for. It decides which fields can exist at all. */
enum class Audience(val key: String, val label: String) {
    STATUS("status", "Status"),
    CUSTOMER("customer", "Customer"),
    WHOLESALER("wholesaler", "Supplier"),
}

/** Every place that writes a message. The wholesaler order kinds share one set of remembered ticks. */
enum class ComposeKind(val key: String) {
    PRODUCT("product"),
    PHOTO("photo"),
    STATUS_MANY("statusMany"),
    PRICE_REPLY("priceReply"),
    ORDER_DETAILS("orderDetails"),
    ORDER_CARDS("orderCards"),
    WHOLESALER_ORDER("wholesalerOrder"),
    WHOLESALER_REMINDER("wholesalerReminder"),
    PAYMENT_REMINDER("paymentReminder"),
    CLAIM("claim"),
    CANCEL_CUSTOMER("cancelCustomer"),
    CANCEL_WHOLESALER("cancelWholesaler"),
    SHIPPED("shipped"),
    INVOICE("invoice"),
    /** Optional messages, offered only where what they say has really happened. */
    PAYMENT_RECEIPT("paymentReceipt"),
    DELIVERED_THANKS("deliveredThanks"),
    REFUND_CONFIRMATION("refundConfirmation"),
    ADVANCE_HELD("advanceHeld");

    /** Who this message can be for, first the one it opens on. */
    val audiences: List<Audience>
        get() = when (this) {
            PRODUCT -> listOf(Audience.STATUS, Audience.CUSTOMER, Audience.WHOLESALER)
            PHOTO -> listOf(Audience.CUSTOMER, Audience.WHOLESALER)
            STATUS_MANY -> listOf(Audience.STATUS)
            WHOLESALER_ORDER, WHOLESALER_REMINDER, CLAIM, CANCEL_WHOLESALER -> listOf(Audience.WHOLESALER)
            else -> listOf(Audience.CUSTOMER)
        }

    val memoryKey: String get() = if (this == WHOLESALER_REMINDER) WHOLESALER_ORDER.key else key

    companion object {
        fun of(key: String): ComposeKind? = entries.firstOrNull { it.key == key }
    }
}

/** The three buttons under "Message for customer". */
enum class PriceVariant(val key: String, val label: String) {
    MESSAGE("msg", "Message"),
    WITH_TERMS("both", "Message + terms"),
    TERMS_ONLY("terms", "Terms only");

    companion object {
        fun of(key: String?): PriceVariant = entries.firstOrNull { it.key == key } ?: MESSAGE
    }
}

/** One tick box of "In the message". [disabled] says why it cannot be used. */
data class Tick(val key: String, val label: String, val default: Boolean, val disabled: String? = null)

/** A saree as a message needs it. [colors] are the ones being offered; [color] is the one on a single photo. */
data class ShareSaree(
    val name: String, val code: String, val notes: String, val colors: List<String>,
    val sellingPrice: Int, val wholesalePrice: Int, val color: String = "",
)

data class ShareLine(
    val name: String, val code: String, val color: String, val quantity: Int,
    val unitPrice: Int, val unitWholesalePrice: Int,
    /** Every color of the saree and its notes, for the customer template. */
    val allColors: List<String> = emptyList(), val notes: String = "",
)

data class ShareOrder(
    val id: Long,
    val customerName: String,
    val delivery: Delivery,
    val lines: List<ShareLine>,
    val total: Int = 0,
    val received: Int = 0,
    val sentOn: String? = null,
    val issueNote: String = "",
    val cancelReason: String = "",
    /** Money held for the customer, and credit held by the wholesaler, on a cancelled order. */
    val advance: Int = 0,
    val credit: Int = 0,
    val splitFromId: Long = 0,
    /** The one payment or refund a receipt or confirmation is about. */
    val payment: SharePayment? = null,
    /** What a payment reminder says will happen, true to how far the order has got. */
    val nextStep: String = com.saayu.collection.domain.OrderRules.NEXT_STEP,
    /** Already taken off [total]. */
    val discount: Int = 0,
)

data class SharePayment(val amount: Int, val method: String, val date: String, val refund: Boolean = false)

data class ShareShipment(val courier: String, val tracking: String, val expected: String)

data class ShareInvoice(val number: String, val shopName: String, val total: Int, val balance: Int)

data class ComposeInput(
    val sarees: List<ShareSaree> = emptyList(),
    val order: ShareOrder? = null,
    val template: String = CustomerMessage.DEFAULT_TEMPLATE,
    val terms: String = "",
    val ownerMobile: String = "",
    val shipment: ShareShipment? = null,
    val invoice: ShareInvoice? = null,
    /** Changed message words by [MessageKind.key]; a message not here is built by the app. */
    val custom: Map<String, String> = emptyMap(),
)

/** The delivery detail ticks, named the same in messages and on cards. */
object DeliveryTicks {
    val keys = listOf("customerName", "contact", "address", "taluka", "district", "state", "pincode")

    fun of(defaults: CardFields): List<Tick> = listOf(
        Tick("customerName", "Receiver name", defaults.customerName),
        Tick("contact", "Mobile", defaults.contact),
        Tick("address", "Address", defaults.address),
        Tick("taluka", "Taluka", defaults.taluka),
        Tick("district", "District", defaults.district),
        Tick("state", "State", defaults.state),
        Tick("pincode", "Pin code", defaults.pincode),
    )

    fun fields(on: Set<String>) = CardFields(
        name = false, code = false, color = false,
        customerName = "customerName" in on, contact = "contact" in on, address = "address" in on,
        taluka = "taluka" in on, district = "district" in on, state = "state" in on, pincode = "pincode" in on,
    )
}
