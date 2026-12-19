package com.saayu.collection

import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.SareeOrder
import com.saayu.collection.domain.Ledger
import com.saayu.collection.domain.OrderRules
import org.junit.Assert.assertEquals
import org.junit.Test

class LedgerTest {
    private fun order(status: OrderStatus, sentAt: Long? = 1L) =
        SareeOrder(id = 1, customerId = 1, sareeId = 1, sellingPrice = 999, wholesalePrice = 799, status = status, sentToWholesalerAt = sentAt)

    @Test fun nothingOwedBeforeSending() {
        assertEquals(0, Ledger.owed(order(OrderStatus.PLACED, sentAt = null), 0))
    }

    @Test fun owesWholesalePriceOnceSent() {
        assertEquals(799, Ledger.owed(order(OrderStatus.SENT_TO_WHOLESALER), 0))
        assertEquals(799, Ledger.owed(order(OrderStatus.SHIPPED), 0))
        assertEquals(799, Ledger.owed(order(OrderStatus.DELIVERED), 0))
    }

    @Test fun partPaymentsReduceWhatIsOwed() {
        assertEquals(299, Ledger.owed(order(OrderStatus.SHIPPED), 500))
        assertEquals(0, Ledger.owed(order(OrderStatus.SHIPPED), 799))
        assertEquals(0, Ledger.owed(order(OrderStatus.SHIPPED), 900))
    }

    @Test fun cancelledOrdersOweNothing() {
        assertEquals(0, Ledger.owed(order(OrderStatus.CANCELLED), 0))
    }

    @Test fun cleanCutoffIsThirtyDaysBack() {
        assertEquals(100 * OrderRules.DAY_MS - 30 * OrderRules.DAY_MS, Ledger.cleanCutoff(100 * OrderRules.DAY_MS))
    }
}
