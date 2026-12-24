package com.saayu.collection

import com.saayu.collection.data.SareeOrder
import com.saayu.collection.domain.OrderState
import com.saayu.collection.ui.orders.OrderFilter
import org.junit.Assert.assertEquals
import org.junit.Test

class OrderArchiveTest {
    private val order = SareeOrder(customerId = 1, sareeId = 1, sellingPrice = 600, wholesalePrice = 500)

    @Test fun archivedOrdersShowOnlyUnderArchived() {
        val archived = order.copy(archivedAt = 1L)
        assertEquals(listOf(OrderFilter.ARCHIVED), OrderFilter.entries.filter { it.shows(archived, OrderState.CANCELLED) })
        assertEquals(listOf(OrderFilter.ALL), OrderFilter.entries.filter { it.shows(order, OrderState.CANCELLED) })
        assertEquals(listOf(OrderFilter.ALL, OrderFilter.SHIPPED), OrderFilter.entries.filter { it.shows(order, OrderState.SHIPPED) })
    }

    @Test fun moneyPendingListsOnlyOrdersThatStillHoldMoney() {
        val pending = OrderFilter.MONEY_PENDING
        org.junit.Assert.assertTrue(pending.shows(order, OrderState.CANCELLED, pending = true))
        org.junit.Assert.assertFalse(pending.shows(order, OrderState.CANCELLED, pending = false))
        // Archiving never hides unsettled money; a settled archived order is under Archived only.
        val archived = order.copy(archivedAt = 1L)
        assertEquals(listOf(OrderFilter.MONEY_PENDING, OrderFilter.ARCHIVED), OrderFilter.entries.filter { it.shows(archived, OrderState.CANCELLED, pending = true) })
        assertEquals(listOf(OrderFilter.ARCHIVED), OrderFilter.entries.filter { it.shows(archived, OrderState.CANCELLED, pending = false) })
    }
}
