package com.saayu.collection

import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.SareeOrder
import com.saayu.collection.domain.DelayAlerts
import com.saayu.collection.domain.OrderRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DelayAlertsTest {
    private val day = OrderRules.DAY_MS
    private fun order(id: Long, status: OrderStatus, expectedAt: Long?) =
        SareeOrder(id = id, customerId = 1, sareeId = 1, sellingPrice = 999, wholesalePrice = 799, status = status, expectedAt = expectedAt)

    @Test fun alertsWhenOrderFirstTurnsLate() {
        val r = DelayAlerts.check(listOf(order(1, OrderStatus.SHIPPED, 10 * day)), emptyList(), 11 * day, emptySet())
        assertEquals(listOf(1L), r.toAlert.map { it.id })
        assertEquals(setOf(1L), r.keepAlerted)
    }

    @Test fun doesNotAlertTwice() {
        val r = DelayAlerts.check(listOf(order(1, OrderStatus.SHIPPED, 10 * day)), emptyList(), 12 * day, setOf(1L))
        assertTrue(r.toAlert.isEmpty())
        assertEquals(setOf(1L), r.keepAlerted)
    }

    @Test fun onTimeOrdersAreIgnored() {
        val r = DelayAlerts.check(listOf(order(1, OrderStatus.SHIPPED, 10 * day)), emptyList(), 9 * day, emptySet())
        assertTrue(r.toAlert.isEmpty())
        assertTrue(r.keepAlerted.isEmpty())
    }

    @Test fun deliveredOrdersAreForgotten() {
        val r = DelayAlerts.check(listOf(order(1, OrderStatus.DELIVERED, 10 * day)), emptyList(), 20 * day, setOf(1L))
        assertTrue(r.toAlert.isEmpty())
        assertTrue(r.keepAlerted.isEmpty())
    }

    @Test fun oldestLateOrderComesFirst() {
        val r = DelayAlerts.check(
            listOf(order(1, OrderStatus.SENT_TO_WHOLESALER, 9 * day), order(2, OrderStatus.SHIPPED, 5 * day)),
            emptyList(), 12 * day, emptySet(),
        )
        assertEquals(listOf(2L, 1L), r.toAlert.map { it.id })
    }
}
