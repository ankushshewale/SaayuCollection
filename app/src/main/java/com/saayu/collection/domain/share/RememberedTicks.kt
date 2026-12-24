package com.saayu.collection.domain.share

import com.saayu.collection.domain.CardFields

/** Which ticks were chosen last, and what they start as before anything was chosen. */
object RememberedTicks {
    /** The card details remembered before the composer, which the image ticks start from. */
    fun legacyCardKey(kind: ComposeKind): String? = when (kind) {
        ComposeKind.PRODUCT -> "saree"
        ComposeKind.ORDER_CARDS, ComposeKind.ORDER_DETAILS -> "order_customer"
        ComposeKind.WHOLESALER_ORDER, ComposeKind.WHOLESALER_REMINDER -> "order_wholesaler"
        else -> null
    }

    fun imageDefault(kind: ComposeKind): CardFields = when (kind) {
        ComposeKind.ORDER_CARDS -> CardFields.ORDER_CUSTOMER
        ComposeKind.WHOLESALER_ORDER, ComposeKind.WHOLESALER_REMINDER -> CardFields.ORDER_WHOLESALER
        // A single photo from the full-screen view goes as it is until a label is ticked.
        ComposeKind.PHOTO -> CardFields(name = false, code = false, color = false)
        else -> CardFields.SAREE
    }

    /**
     * The message ticks of an order before anything was chosen here: the delivery details follow the choice made
     * on the older card sheet, so the message and the card start alike.
     */
    fun messageSeed(kind: ComposeKind, legacy: CardFields?): Map<String, Boolean> {
        if (legacy == null || kind !in setOf(ComposeKind.ORDER_DETAILS, ComposeKind.WHOLESALER_ORDER, ComposeKind.WHOLESALER_REMINDER)) return emptyMap()
        return mapOf(
            "customerName" to legacy.customerName, "contact" to legacy.contact, "address" to legacy.address,
            "taluka" to legacy.taluka, "district" to legacy.district, "state" to legacy.state, "pincode" to legacy.pincode,
        )
    }
}
