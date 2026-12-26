package com.saayu.collection.domain.share

import com.saayu.collection.domain.Delivery

/** A made-up order for the editors' previews, so a preview reads exactly as the real message would. */
object MessageSamples {
    private val lines = listOf(
        ShareLine("Demo Paithani", "DP-01", "Wine", 2, 1500, 1200, listOf("Wine"), "Soft silk with zari pallu"),
        ShareLine("Demo Cotton Jari", "DC-07", "Teal", 1, 900, 750, listOf("Teal"), ""),
    )

    fun input(kind: MessageKind, text: String, terms: String, template: String): ComposeInput {
        val order = ShareOrder(
            52, "Asha Demo", Delivery(
                "", "Asha Demo", "90000 00001", "12 Demo Lane, Demo", street = "12 Demo Lane", taluka = "Demo", district = "Demo", state = "Maharashtra", pincode = "400000",
            ), lines,
            total = 3750, discount = 150, received = 1650, sentOn = "26 Dec 2026", issueNote = "A stain on one saree", cancelReason = "",
            advance = 900, credit = 750,
            payment = SharePayment(1650, "UPI", "26 Dec 2026", refund = kind == MessageKind.REFUND_CONFIRMATION),
        )
        return ComposeInput(
            order = order, template = template, terms = terms, ownerMobile = "90000 00000",
            shipment = ShareShipment("India Post", "XX000000000IN", "3 Jan 2027"),
            invoice = ShareInvoice("SC-0052", "Saayu\u2019s Collection", 3900, 2250),
            custom = mapOf(kind.key to text),
        )
    }

    /** Every tick on, so the preview shows each line. */
    fun preview(kind: MessageKind, text: String, terms: String, template: String): String {
        val input = input(kind, text, terms, template)
        val audience = kind.compose.audiences.first()
        val on = ComposeText.ticks(kind.compose, audience, input).map { it.key }.toSet()
        return ComposeText.text(kind.compose, audience, input, on)
    }
}
