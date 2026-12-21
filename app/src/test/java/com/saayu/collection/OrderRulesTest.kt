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
        assertEquals(OrderState.BALANCE_DUE, OrderRules.state(order(), 0, 0))
        assertEquals(OrderState.BALANCE_DUE, OrderRules.state(order(), 500, 0))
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

    @Test fun confirmedOrderNeedsPaymentBeforeShipping() {
        val o = order(OrderStatus.CONFIRMED)
        assertEquals(OrderState.CONFIRMED, OrderRules.state(o, 999, 0, paidOut = 0))
        assertEquals(OrderState.CONFIRMED, OrderRules.state(o, 999, 0, paidOut = 500))
        assertEquals(OrderState.READY_TO_SHIP, OrderRules.state(o, 999, 0, paidOut = 799))
        assertTrue(OrderRules.canPayWholesaler(o, 0))
        assertFalse(OrderRules.canPayWholesaler(o, 799))
        assertEquals(799, OrderRules.wholesalerDue(o, 0))
        assertFalse(OrderRules.canShip(o, 798))
        assertTrue(OrderRules.canShip(o, 799))
    }

    @Test fun onlyASentOrderCanBeConfirmed() {
        assertTrue(OrderRules.canConfirm(order(OrderStatus.SENT_TO_WHOLESALER)))
        assertFalse(OrderRules.canConfirm(order(OrderStatus.PLACED)))
        assertFalse(OrderRules.canConfirm(order(OrderStatus.CONFIRMED)))
        assertFalse(OrderRules.canConfirm(order(OrderStatus.SHIPPED)))
    }

    @Test fun pricesCanBeEditedUntilShipped() {
        assertTrue(OrderRules.canEditPrices(order(OrderStatus.PLACED)))
        assertTrue(OrderRules.canEditPrices(order(OrderStatus.SENT_TO_WHOLESALER)))
        assertTrue(OrderRules.canEditPrices(order(OrderStatus.CONFIRMED)))
        assertFalse(OrderRules.canEditPrices(order(OrderStatus.SHIPPED)))
        assertFalse(OrderRules.canEditPrices(order(OrderStatus.DELIVERED)))
        assertFalse(OrderRules.canEditPrices(order(OrderStatus.CANCELLED)))
    }

    @Test fun wholesalerPriceIsFixedOnceItIsPaid() {
        assertFalse(OrderRules.canEditWholesalerPrice(order(OrderStatus.PLACED), 0))
        assertTrue(OrderRules.canEditWholesalerPrice(order(OrderStatus.SENT_TO_WHOLESALER), 0))
        assertTrue(OrderRules.canEditWholesalerPrice(order(OrderStatus.CONFIRMED), 0))
        assertFalse(OrderRules.canEditWholesalerPrice(order(OrderStatus.CONFIRMED), 100))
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
        val m = OrderRules.wholesalerMessage(listOf(OrderRules.Line("Georgette Handwork", "VK4498", "", 1, 799)), "Meena Jadhav", "98765 43210", "Pune")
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

    @Test fun wholesalerMessageListsEveryItemWithQuantityAndTotal() {
        val m = OrderRules.wholesalerMessage(
            listOf(OrderRules.Line("Silk", "S1", "Red", 2, 500), OrderRules.Line("Cotton", "", "Blue", 1, 300)),
            "Meena", "", "",
        )
        assertEquals(
            "New order from Saayu's Collection\n\n1. Silk\n   Code: S1\n   Color: Red\n   Quantity: 2\n   Price: \u20B9500 each\n" +
                "2. Cotton\n   Color: Blue\n   Quantity: 1\n   Price: \u20B9300\n\nTotal: \u20B91,300\n\nCustomer: Meena",
            m,
        )
    }

    @Test fun itemsPhraseForOneAndMany() {
        assertEquals("Silk saree", OrderRules.itemsPhrase(listOf("Silk")))
        assertEquals("2 sarees (Silk, Cotton)", OrderRules.itemsPhrase(listOf("Silk", "Cotton")))
    }

    @Test fun totalIsPriceTimesQuantity() {
        assertEquals(1300, OrderRules.total(listOf(500 to 2, 300 to 1)))
    }
}
