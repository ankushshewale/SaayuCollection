package com.saayu.collection

import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.SareeOrder
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.OrderState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderRulesTest {
    private val day = OrderRules.DAY_MS
    private fun order(
        status: OrderStatus = OrderStatus.PLACED,
        price: Int = 999,
        expectedAt: Long? = null,
        issue: String = "",
    ) = SareeOrder(id = 1, customerId = 1, sareeId = 1, sellingPrice = price, wholesalePrice = 799,
        status = status, expectedAt = expectedAt, issueNote = issue)

    @Test fun paymentStates() {
        assertEquals(OrderState.UNPAID, OrderRules.state(order(), 0, 0))
        assertEquals(OrderState.PART_PAID, OrderRules.state(order(), 500, 0))
        assertEquals(OrderState.TO_SEND, OrderRules.state(order(), 999, 0))
        assertEquals(OrderState.TO_SEND, OrderRules.state(order(), 1200, 0))
    }

    @Test fun sendingIsBlockedUntilPaidInFull() {
        assertFalse(OrderRules.canSendToWholesaler(order(), 0))
        assertFalse(OrderRules.canSendToWholesaler(order(), 998))
        assertTrue(OrderRules.canSendToWholesaler(order(), 999))
    }

    @Test fun cannotSendTwiceOrWhenCancelledOrInIssue() {
        assertFalse(OrderRules.canSendToWholesaler(order(OrderStatus.SENT_TO_WHOLESALER), 999))
        assertFalse(OrderRules.canSendToWholesaler(order(OrderStatus.CANCELLED), 999))
        assertFalse(OrderRules.canSendToWholesaler(order(issue = "damaged"), 999))
    }

    @Test fun delayedOnlyAfterExpectedDate() {
        val o = order(OrderStatus.SHIPPED, expectedAt = 10 * day)
        assertEquals(OrderState.SHIPPED, OrderRules.state(o, 999, 10 * day))
        assertEquals(OrderState.DELAYED, OrderRules.state(o, 999, 10 * day + 1))
        val sent = order(OrderStatus.SENT_TO_WHOLESALER, expectedAt = 10 * day)
        assertEquals(OrderState.SENT, OrderRules.state(sent, 999, 5 * day))
        assertEquals(OrderState.DELAYED, OrderRules.state(sent, 999, 11 * day))
    }

    @Test fun deliveredIsNeverDelayed() {
        val o = order(OrderStatus.DELIVERED, expectedAt = 1)
        assertEquals(OrderState.DELIVERED, OrderRules.state(o, 999, 100 * day))
    }

    @Test fun issueAndCancelledWin() {
        assertEquals(OrderState.ISSUE, OrderRules.state(order(OrderStatus.DELIVERED, issue = "torn"), 999, 0))
        assertEquals(OrderState.CANCELLED, OrderRules.state(order(OrderStatus.CANCELLED, issue = "x"), 0, 0))
    }

    @Test fun shippingNeedsCourierAndTracking() {
        assertEquals("Choose the courier", OrderRules.shippingError("", "D1"))
        assertEquals("Enter the tracking number", OrderRules.shippingError("DTDC", "  "))
        assertNull(OrderRules.shippingError("DTDC", "D1"))
    }

    @Test fun expectedDate() {
        assertEquals(8 * day, OrderRules.expectedAt(0, 8))
    }

    @Test fun whatsappNumbers() {
        assertEquals("919876543210", OrderRules.whatsappNumber("98765 43210"))
        assertEquals("919876543210", OrderRules.whatsappNumber("+91 98765-43210"))
        assertEquals("919876543210", OrderRules.whatsappNumber("09876543210"))
        assertEquals("https://wa.me/919876543210?text=Hi%20there%0AOk", OrderRules.waLink("98765 43210", "Hi there\nOk"))
    }

    @Test fun wholesalerMessageSkipsEmptyLines() {
        val m = OrderRules.wholesalerMessage("Georgette Handwork", "VK4498", "", 799, "Meena Jadhav", "98765 43210", "Pune")
        assertEquals(
            "New order from Saayu's Collection\n\nSaree: Georgette Handwork\nCode: VK4498\nPrice: \u20B9799\n\n" +
                "Customer: Meena Jadhav\nMobile: 98765 43210\nAddress: Pune",
            m,
        )
    }

    @Test fun remainingNeverNegative() {
        assertEquals(0, OrderRules.remaining(999, 1200))
        assertEquals(449, OrderRules.remaining(999, 550))
    }
}
