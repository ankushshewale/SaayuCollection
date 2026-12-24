package com.saayu.collection.domain.share

import com.saayu.collection.domain.CardFields
import com.saayu.collection.domain.CustomerMessage
import com.saayu.collection.domain.Invoice
import com.saayu.collection.domain.InvoiceData
import com.saayu.collection.domain.InvoiceLine
import com.saayu.collection.domain.InvoicePayment
import com.saayu.collection.domain.Money
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.share.ShareFixtures.defaults
import com.saayu.collection.domain.share.ShareFixtures.message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** With the default ticks each message is what the app wrote before the composer (decisions D4 and D6 apart). */
class ComposeTextTest {
    private val s = ShareFixtures.saree
    private val o = ShareFixtures.order
    private val terms = ShareFixtures.TERMS
    private val lines = o.lines.map { OrderRules.Line(it.name, it.code, it.color, it.quantity, it.unitWholesalePrice) }
    private val details = CustomerMessage.detailsOf(s.notes)

    @Test fun statusAsBefore() {
        val before = CustomerMessage.statusCaption(s.name, s.code, emptyList(), s.notes)
        assertEquals(before, message(ComposeKind.PRODUCT, Audience.STATUS))
        assertEquals(before, message(ComposeKind.STATUS_MANY, Audience.STATUS))
    }

    @Test fun customerShareIsAsBeforeWithoutTheColorList() {
        assertEquals("Paithani Silk\nCode: SC-101\n\n$details", message(ComposeKind.PRODUCT, Audience.CUSTOMER))
        assertEquals("Paithani Silk\nCode: SC-101\nAvailable colors: Wine, Teal\n\n$details", message(ComposeKind.PRODUCT, Audience.CUSTOMER, change = { it + "colors" }))
        assertEquals("Paithani Silk\nCode: SC-101\nPrice: \u20B92,900\n\n$details\n\n$terms", message(ComposeKind.PRODUCT, Audience.CUSTOMER, change = { it + "price" + "terms" }))
    }

    @Test fun availabilityQuestionAsBefore() =
        assertEquals("Is this saree available in these colors?", message(ComposeKind.PRODUCT, Audience.WHOLESALER))

    @Test fun photoCustomerIsAsBeforeWithoutThePrice() {
        assertEquals("Paithani Silk\nCode: SC-101\nColor: Wine\n\n$details", message(ComposeKind.PHOTO, Audience.CUSTOMER))
        assertEquals("Paithani Silk\nCode: SC-101\nColor: Wine\n\n$details\n\nPrice: \u20B92900", message(ComposeKind.PHOTO, Audience.CUSTOMER, change = { it + "price" }))
    }

    @Test fun photoWholesalerAsBefore() =
        assertEquals("Paithani Silk\nCode: SC-101\nColor: Wine\n\n$details\n\nPrice: \u20B92450", message(ComposeKind.PHOTO, Audience.WHOLESALER))

    @Test fun priceReplyAsBefore() {
        val before = CustomerMessage.render(CustomerMessage.DEFAULT_TEMPLATE, s.name, s.code, s.sellingPrice, s.colors, "", details)
        assertEquals(before, message(ComposeKind.PRICE_REPLY, Audience.CUSTOMER))
        assertEquals(CustomerMessage.withTerms(before, terms), message(ComposeKind.PRICE_REPLY, Audience.CUSTOMER, variant = PriceVariant.WITH_TERMS))
        assertEquals(terms, message(ComposeKind.PRICE_REPLY, Audience.CUSTOMER, variant = PriceVariant.TERMS_ONLY))
        assertEquals("Hi! Paithani Silk (SC-101) is available.\n\n$details", message(ComposeKind.PRICE_REPLY, Audience.CUSTOMER, change = { it - "price" }))
    }

    @Test fun ownTemplateDecidesThePrice() {
        val input = ShareFixtures.input.copy(template = "Namaste! {name}\nOnly {price}")
        assertFalse("price" in defaults(ComposeKind.PRICE_REPLY, Audience.CUSTOMER, input))
        assertEquals("your template decides", ComposeText.ticks(ComposeKind.PRICE_REPLY, Audience.CUSTOMER, input).first { it.key == "price" }.disabled)
        assertEquals("Namaste! Paithani Silk\nOnly \u20B92,900", message(ComposeKind.PRICE_REPLY, Audience.CUSTOMER, input))
        val colors = ShareFixtures.input.copy(template = "{name}: {colors}")
        assertEquals("your template decides", ComposeText.ticks(ComposeKind.PRICE_REPLY, Audience.CUSTOMER, colors).first { it.key == "colors" }.disabled)
    }

    @Test fun orderDetailsAsBefore() {
        val parts = o.lines.joinToString("\n\n") {
            CustomerMessage.render(CustomerMessage.DEFAULT_TEMPLATE, it.name, it.code, it.unitPrice, it.allColors, "", CustomerMessage.detailsOf(it.notes))
        }
        val deliver = OrderRules.deliveryLines(o.delivery, CardFields.ORDER_CUSTOMER)
        assertEquals(CustomerMessage.withTerms("$parts\n\n*Deliver to*\n${deliver.joinToString("\n")}", terms), message(ComposeKind.ORDER_DETAILS, Audience.CUSTOMER))
    }

    @Test fun orderCardNoteAsBefore() = assertEquals(
        "Hi Meera Deshpande, your order is confirmed. Please check the details on each card and tell me if anything is wrong.",
        message(ComposeKind.ORDER_CARDS, Audience.CUSTOMER),
    )

    @Test fun wholesalerMessagesAsBefore() {
        assertEquals(OrderRules.wholesalerMessage(lines, o.delivery, CardFields.ORDER_WHOLESALER, ShareFixtures.MY), message(ComposeKind.WHOLESALER_ORDER, Audience.WHOLESALER))
        assertEquals(OrderRules.wholesalerReminder(lines, o.delivery, CardFields.ORDER_WHOLESALER, ShareFixtures.MY, "20 Dec"), message(ComposeKind.WHOLESALER_REMINDER, Audience.WHOLESALER))
        val noPrice = message(ComposeKind.WHOLESALER_ORDER, Audience.WHOLESALER, change = { it - "wprice" })
        assertFalse(noPrice.contains('\u20B9'))
        assertTrue(noPrice.contains("Qty: 2"))
    }

    @Test fun otherOrderMessagesAsBefore() {
        assertEquals(OrderRules.reminderMessage(o.customerName, OrderRules.itemsPhrase(listOf("Paithani Silk", "Cotton")), 2800), message(ComposeKind.PAYMENT_REMINDER, Audience.CUSTOMER))
        assertEquals(
            "Hi, there is a problem with an order.\nOrder #27: Paithani Silk, Cotton x2\nCustomer: Meera Deshpande\nIssue: Small tear\nI will share the unboxing video.",
            message(ComposeKind.CLAIM, Audience.WHOLESALER),
        )
        assertEquals(Money.customerNote(o.customerName, listOf("Paithani Silk", "Cotton"), o.cancelReason, 1900), message(ComposeKind.CANCEL_CUSTOMER, Audience.CUSTOMER))
        assertEquals(
            Money.wholesalerNote(27, listOf("Paithani Silk SC-101 Wine \u00D7 1", "Cotton SC-102 Teal \u00D7 2"), o.cancelReason, 3950),
            message(ComposeKind.CANCEL_WHOLESALER, Audience.WHOLESALER),
        )
        assertEquals(
            OrderRules.shippedMessage(o.customerName, listOf("Paithani Silk" to 1, "Cotton" to 2), "India Post", "EX000000000IN", "1 Jan 2027"),
            message(ComposeKind.SHIPPED, Audience.CUSTOMER),
        )
    }

    @Test fun invoiceCaptionAsBefore() {
        val data = InvoiceData(
            "SC-0027", "", "Saayu's Collection", "", "", "", "", "",
            listOf(InvoiceLine("a", "", "", 1, 4700)), listOf(InvoicePayment("", "UPI", 1900)),
        )
        assertEquals(Invoice.caption(data), message(ComposeKind.INVOICE, Audience.CUSTOMER))
    }

    @Test fun priceStartsOnOnlyForPriceReplyAndOrderDetails() {
        assertTrue("price" in defaults(ComposeKind.PRICE_REPLY, Audience.CUSTOMER))
        assertTrue("price" in defaults(ComposeKind.ORDER_DETAILS, Audience.CUSTOMER))
        assertFalse("price" in defaults(ComposeKind.PRODUCT, Audience.CUSTOMER))
        assertFalse("price" in defaults(ComposeKind.PHOTO, Audience.CUSTOMER))
        for (kind in listOf(ComposeKind.PRODUCT, ComposeKind.STATUS_MANY)) {
            assertTrue(ComposeText.ticks(kind, Audience.STATUS, ShareFixtures.input).none { it.key == "price" || it.key == "wprice" })
        }
    }

    @Test fun eachSideHasNoFieldForTheOthersMoney() {
        for (kind in ComposeKind.entries) for (audience in kind.audiences) {
            val keys = ComposeText.ticks(kind, audience, ShareFixtures.input).map { it.key }
            val forWholesaler = audience == Audience.WHOLESALER
            assertFalse("$kind $audience", if (forWholesaler) "price" in keys else "wprice" in keys || "credit" in keys)
        }
    }
}
