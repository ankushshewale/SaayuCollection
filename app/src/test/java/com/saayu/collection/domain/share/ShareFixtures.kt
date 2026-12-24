package com.saayu.collection.domain.share

import com.saayu.collection.domain.Delivery

object ShareFixtures {
    const val TERMS = "*Terms*\n- Full payment before the order is sent\n- No return."
    const val MY = "9222222222"
    val saree = ShareSaree("Paithani Silk", "SC-101", "Pure silk blend with zari border\nContrast blouse piece included\nPrice 2450", listOf("Wine", "Teal"), 2900, 2450, "Wine")
    val delivery = Delivery("Home", "Meera Deshpande", "9000000000", "Flat 4, College Road, Sinnar", "Flat 4, College Road", "Sinnar", "Nashik", "Maharashtra", "422103")
    val lines = listOf(
        ShareLine("Paithani Silk", "SC-101", "Wine", 1, 2900, 2450, listOf("Wine", "Teal"), saree.notes),
        ShareLine("Cotton", "SC-102", "Teal", 2, 900, 750, listOf("Teal"), "Soft cotton"),
    )
    val order = ShareOrder(27, "Meera Deshpande", delivery, lines, total = 4700, received = 1900, sentOn = "20 Dec", issueNote = "Small tear", cancelReason = "Out of stock", advance = 1900, credit = 3950)
    val input = ComposeInput(listOf(saree), order, terms = TERMS, ownerMobile = MY, shipment = ShareShipment("India Post", "EX000000000IN", "1 Jan 2027"), invoice = ShareInvoice("SC-0027", "Saayu's Collection", 4700, 2800))
    val sensitive = Sensitive(
        listOf(WholesalerContact("Demo Textiles", "9111111111")), setOf(2450, 750), setOf(450, 150), setOf(2900, 900), listOf(MY, "9000000000"),
    )

    fun defaults(kind: ComposeKind, audience: Audience, input: ComposeInput = ShareFixtures.input) =
        TickMemory.on(ComposeText.ticks(kind, audience, input), emptyMap())

    fun message(kind: ComposeKind, audience: Audience, input: ComposeInput = ShareFixtures.input, change: (Set<String>) -> Set<String> = { it }, variant: PriceVariant = PriceVariant.MESSAGE) =
        ComposeText.text(kind, audience, input, change(defaults(kind, audience, input)), variant)
}
