package com.saayu.collection

import com.saayu.collection.domain.OrderRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class ShippedMessageTest {
    private val anjani = "Shree Anjani Courier"

    private fun message(vararg items: Pair<String, Int>, courier: String = anjani, tracking: String = "1000000000", expected: String = "31 Dec 2026") =
        OrderRules.shippedMessage("Asha Demo", items.toList(), courier, tracking, expected)

    private val tail = "\n\n*Tracking number:* 1000000000\n*Expected delivery:* 31 Dec 2026\n\n*Track here:*\nhttps://shreeanjani.co.in/tracking/?awb=1000000000"

    @Test fun oneSareeNeverSaysSareeTwice() {
        assertEquals("Hi Asha! Your Demo Paithani Silk Saree has been shipped by $anjani.$tail", message("Demo Paithani Silk Saree" to 1))
        assertTrue(message("Demo Linen" to 1).startsWith("Hi Asha! Your Demo Linen saree has been shipped"))
        assertTrue(message("Demo SARI" to 1).startsWith("Hi Asha! Your Demo SARI has been"))
    }

    @Test fun twoAndThreeSareesKeepEveryName() {
        assertEquals("Hi Asha! Your 2 sarees (Demo A \u00D72) have been shipped by $anjani.$tail", message("Demo A" to 1, "demo a " to 1))
        assertEquals("Hi Asha! Your 3 sarees (Demo A \u00D72, Demo B) have been shipped by $anjani.$tail", message("Demo A" to 1, "Demo B" to 1, "Demo A" to 1))
        assertTrue(message("Demo A" to 1, "Demo B" to 1, "Demo C" to 1).contains("3 sarees (Demo A, Demo B, Demo C)"))
    }

    @Test fun fourOrMoreListTwoProductsAndCountTheRest() {
        assertEquals(
            "Hi Asha! Your order of 6 sarees has been shipped by $anjani.\n\n\u2022 Demo A \u00D72\n\u2022 Demo B \u00D71\n\u2022 + 3 more sarees$tail",
            message("Demo A" to 1, "Demo B" to 1, "Demo C" to 2, "Demo A" to 1, "Demo D" to 1),
        )
        assertTrue(message("Demo A" to 2, "Demo B" to 1, "Demo C" to 1).contains("\u2022 + 1 more saree\n\n"))
        assertFalse(message("Demo A" to 2, "Demo B" to 2).contains("more"))
        assertTrue(message("Demo A" to 9).contains("order of 9 sarees has been shipped by $anjani.\n\n\u2022 Demo A \u00D79\n\n"))
    }

    @Test fun eachCourierGetsItsOwnLinkOrNone() {
        val post = message("Demo A" to 1, courier = "India Post", tracking = "EE123456785IN")
        assertTrue(post.endsWith("*Track here* (enter the tracking number):\nhttps://www.indiapost.gov.in/"))
        val other = message("Demo A" to 1, courier = "Demo Cargo")
        assertTrue(other.contains("shipped by Demo Cargo.") && !other.contains("http"))
        assertFalse(message("Demo A" to 1, courier = "Other").contains(" by "))
    }

    @Test fun missingDetailsAreLeftOut() {
        assertEquals("Hi! Your order has been shipped.", OrderRules.shippedMessage("", emptyList(), "", "", "-"))
        val noNumber = message("Demo A" to 1, tracking = " ", expected = "")
        assertEquals("Hi Asha! Your Demo A saree has been shipped by $anjani.", noNumber)
        assertFalse(message("" to 2).contains("()"))
    }

    @Test fun theWhatsAppLinkCarriesTheTextExactly() {
        val text = message("Demo A & B + C" to 4, tracking = "A B/1")
        val link = OrderRules.waLink("9000000000", text)
        assertTrue(link.startsWith("https://wa.me/919000000000?text="))
        assertFalse(link.substringAfter("text=").contains(Regex("[ +&\n\\\\]")))
        assertEquals(text, URLDecoder.decode(link.substringAfter("text="), "UTF-8"))
        assertFalse(text.contains("\\n") || text.contains("**"))
        assertTrue(text.contains("?awb=A+B%2F1"))
    }
}
