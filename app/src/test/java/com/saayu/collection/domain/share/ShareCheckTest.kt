package com.saayu.collection.domain.share

import com.saayu.collection.domain.share.ShareFixtures.message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareCheckTest {
    private fun check(line: String, audience: Audience = Audience.CUSTOMER) =
        ShareCheck.check(listOf(line), audience, ShareFixtures.sensitive).firstOrNull()

    private fun blocked(line: String, audience: Audience = Audience.CUSTOMER) = assertEquals(line, true, check(line, audience)?.block)
    private fun warned(line: String, audience: Audience = Audience.CUSTOMER) = assertEquals(line, false, check(line, audience)?.block)
    private fun clean(line: String, audience: Audience = Audience.CUSTOMER) = assertNull(line, check(line, audience))

    @Test fun clearSupplierAndCostAreBlocked() {
        blocked("Supplied by Demo Textiles")
        blocked("supplied by DEMO   textiles", Audience.STATUS)
        blocked("Call 91111 11111")
        blocked("Call +91 91111-11111")
        blocked("Wholesale price: \u20B92,450")
        blocked("cost price is rs. 750")
        blocked("Margin 450")
    }

    @Test fun doubtfulLinesOnlyWarn() {
        warned("From our supplier")
        warned("Wholesale lot")
        warned("Demo collection stock")
        warned("Call 93333 33333")
        warned("Best rate 2450")
        warned("Only \u20B9999 today", Audience.STATUS)
    }

    @Test fun amountsAloneAndOurOwnWordsAreFine() {
        clean("Design no. 2450")
        clean("2 inch margin")
        clean("I will send it to the wholesaler as soon as the payment is received.")
        clean("Only \u20B92,450")
        clean("Mobile: 9000000000")
        clean("Saayu's mobile: 92222 22222")
    }

    @Test fun wholesalerNeverGetsTheSellingPrice() {
        blocked("Selling price \u20B92,900", Audience.WHOLESALER)
        blocked("Customer paid: 2900", Audience.WHOLESALER)
        warned("Good profit on this", Audience.WHOLESALER)
        warned("Price: \u20B92,900", Audience.WHOLESALER)
        clean("Price: \u20B92,450", Audience.WHOLESALER)
        clean("Design no. 2900", Audience.WHOLESALER)
        clean("Demo Textiles, please ship", Audience.WHOLESALER)
    }

    @Test fun aNumberThatIsAlsoOursIsNotASupplierLeak() {
        val shared = ShareFixtures.sensitive.copy(ownNumbers = listOf("9111111111"))
        assertTrue(ShareCheck.check(listOf("Mobile: 9111111111"), Audience.CUSTOMER, shared).isEmpty())
    }

    @Test fun builtInMessagesRaiseNothing() {
        for (kind in ComposeKind.entries) for (audience in kind.audiences) for (variant in PriceVariant.entries) {
            val everything = ComposeText.ticks(kind, audience, ShareFixtures.input, variant).map { it.key }.toSet()
            for (on in listOf(ShareFixtures.defaults(kind, audience), everything)) {
                val text = ComposeText.text(kind, audience, ShareFixtures.input, on, variant)
                val found = ShareCheck.check(listOf(text), audience, ShareFixtures.sensitive)
                // A price on Status can only be typed: there is no tick for it.
                assertTrue("$kind $audience $found", found.isEmpty())
            }
        }
    }
}
