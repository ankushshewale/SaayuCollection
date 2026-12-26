package com.saayu.collection.domain.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageTemplatesTest {
    private val terms = "No returns."
    private val priceTemplate = com.saayu.collection.domain.CustomerMessage.DEFAULT_TEMPLATE

    private fun write(kind: MessageKind, custom: String?): String {
        val input = MessageSamples.input(kind, custom.orEmpty(), terms, priceTemplate).let { if (custom == null) it.copy(custom = emptyMap()) else it }
        val audience = kind.compose.audiences.first()
        return ComposeText.text(kind.compose, audience, input, ComposeText.ticks(kind.compose, audience, input).map { it.key }.toSet())
    }

    /** Opening a message and saving it unchanged must not change what is sent. */
    @Test fun theDefaultWordsReadLikeTheAppsOwnMessage() {
        val different = MessageKind.entries.mapNotNull { k ->
            val own = write(k, null)
            val words = write(k, k.default)
            if (own == words) null else "== ${k.name}\n-- app\n$own\n-- words\n$words"
        }
        assertEquals("", different.joinToString("\n"))
    }

    @Test fun everyDefaultCanBeSaved() = MessageKind.entries.forEach { assertNull(it.name, Templates.problem(it, it.default)) }

    @Test fun aMisspelledOrMissingPlaceholderIsRefused() {
        val kind = MessageKind.PAYMENT_REMINDER
        assertEquals("{nmae} is not a placeholder. Did you mean {name}?", Templates.problem("Hi {nmae}", listOf("name", "price")))
        assertTrue(Templates.problem(kind, "Hi {cost}: {balance}")!!.startsWith("{cost} is not a placeholder."))
        assertNull(Templates.problem(kind, "Please pay."))
        assertTrue(Templates.problem(kind, "  ") != null)
        // A remark, never a refusal.
        assertNull(Templates.problem(MessageKind.ADVANCE_HELD, "Refund of {advance}"))
        assertEquals(1, Templates.notes(MessageKind.ADVANCE_HELD, "Refund of {advance}").size)
    }

    @Test fun aPlaceholderWithOneBracketIsRefused() {
        val kind = MessageKind.PAYMENT_REMINDER
        assertEquals("\"{first_name\" is missing a bracket.", Templates.problem(kind, "Hi {first_name, {balance} due"))
        assertEquals("\"first_name}\" is missing a bracket.", Templates.problem(kind, "Hi first_name}, {balance} due"))
        assertEquals("\"{name\" is missing a bracket.", Templates.problem("Hi {name ({price})", listOf("name", "price")))
        assertNull(Templates.problem(kind, "Hi {first_name} :} {balance} due"))
    }

    @Test fun aLineWithoutItsDetailIsLeftOut() {
        assertEquals(
            "Hi Asha!\nBye",
            Templates.render("Hi {first_name}!\n*Tracking:* {tracking}\nBye", mapOf("first_name" to "Asha", "tracking" to "")),
        )
        assertEquals("Sorry. Thank you!", Templates.render("Sorry. {held_sentence} Thank you!", mapOf("held_sentence" to "")))
    }

    @Test fun noMessageOffersTheOtherSidesData() {
        MessageKind.entries.forEach { k ->
            val barred = if (k.supplier) listOf("received", "balance", "total", "advance", "profit")
            else listOf("items_with_cost", "credit_sentence", "my_mobile", "supplier", "cost")
            assertEquals(k.name, emptyList<String>(), k.placeholders.filter { it in barred })
        }
    }

    @Test fun nothingIsCompulsory() = MessageKind.entries.forEach {
        assertNull(it.name, Templates.problem(it, "Hello."))
        assertEquals(it.name, "Hello.", write(it, "Hello.").trim())
    }

    /** The picker offers what the app can fill: every detail saves alone and renders from sample data. */
    @Test fun everyOfferedDetailSavesAndIsFilled() = MessageKind.entries.forEach { k ->
        assertEquals(k.name, k.placeholders, MessageFields.list(k).map { it.token })
        k.placeholders.forEach { token ->
            assertNull("${k.name} $token", Templates.problem(k, "{$token}"))
            val out = write(k, "Here {$token}")
            assertFalse("${k.name} $token: $out", out.contains("{"))
        }
    }

    @Test fun theMissingDetailsAreNowOffered() {
        MessageKind.entries.filter { !it.supplier }.forEach { k ->
            assertEquals(k.name, emptyList<String>(), listOf("customer", "order_no").filter { it !in k.placeholders })
            if (k != MessageKind.ORDER_CARDS) assertTrue(k.name, "greeting" in k.placeholders)
        }
        assertTrue("greeting" in MessageKind.ORDER_CARDS.placeholders)
        assertTrue("terms" in MessageFields.price().map { it.token })
    }

    @Test fun aTickWithNoPlaceInTheWordsIsSwitchedOff() {
        val input = MessageSamples.input(MessageKind.PAYMENT_REMINDER, "Please pay {balance}.", terms, priceTemplate)
        val ticks = ComposeText.ticks(ComposeKind.PAYMENT_REMINDER, Audience.CUSTOMER, input)
        assertEquals(ComposeText.NOT_IN_WORDS, ticks.first { it.key == "totals" }.disabled)
    }

    @Test fun aReceiptNeedsItsPaymentAndARefundConfirmationARefund() {
        val sample = MessageSamples.input(MessageKind.PAYMENT_RECEIPT, MessageKind.PAYMENT_RECEIPT.default, "", "")
        fun text(kind: ComposeKind, input: ComposeInput) = ComposeText.text(kind, Audience.CUSTOMER, input, emptySet())
        assertTrue(text(ComposeKind.PAYMENT_RECEIPT, sample).isNotEmpty())
        // A payment received is never confirmed as a refund, and no payment means no message.
        assertEquals("", text(ComposeKind.REFUND_CONFIRMATION, sample.copy(custom = emptyMap())))
        assertEquals("", text(ComposeKind.PAYMENT_RECEIPT, sample.copy(order = sample.order!!.copy(payment = null), custom = emptyMap())))
        assertFalse(text(ComposeKind.DELIVERED_THANKS, sample.copy(custom = emptyMap())).isEmpty())
    }
}
