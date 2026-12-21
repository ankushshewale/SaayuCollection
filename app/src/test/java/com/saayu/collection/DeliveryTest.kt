package com.saayu.collection

import com.saayu.collection.data.Customer
import com.saayu.collection.data.CustomerAddress
import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.SareeOrder
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.delivery
import com.saayu.collection.domain.shippedTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeliveryTest {
    private val customer = Customer(id = 1, name = "Meera Joshi", mobile = "9000000001")
    private val order = SareeOrder(id = 1, customerId = 1, sareeId = 1, sellingPrice = 999, wholesalePrice = 799)

    @Test fun orderKeepsACopyOfTheAddress() {
        val home = CustomerAddress(id = 7, customerId = 1, label = "Home", address = "B-702, Lotus Heights", city = "Mumbai", pincode = "400069")
        val placed = order.shippedTo(home, customer)
        assertEquals(7L, placed.addressId)
        // Editing the saved address later does not change the order.
        val edited = home.copy(address = "Somewhere else")
        assertTrue(placed.shipAddress.contains("Lotus Heights"))
        assertFalse(placed.shipAddress.contains(edited.address))
    }

    @Test fun receiverOfTheAddressIsUsedWhenSet() {
        val office = CustomerAddress(id = 8, customerId = 1, label = "Office", receiverName = "Rohan Joshi", receiverMobile = "9111111111", address = "BKC")
        val d = order.shippedTo(office, customer).delivery(customer)
        assertEquals("Rohan Joshi", d.name)
        assertEquals("9111111111", d.mobile)
        assertEquals("Office", d.label)
    }

    @Test fun customerIsTheReceiverWhenTheAddressHasNone() {
        val home = CustomerAddress(id = 7, customerId = 1, label = "Home", address = "Pune")
        val d = order.shippedTo(home, customer).delivery(customer)
        assertEquals("Meera Joshi", d.name)
        assertEquals("9000000001", d.mobile)
    }

    @Test fun addressIsLockedOnceShipped() {
        assertTrue(OrderRules.canChangeAddress(order))
        assertTrue(OrderRules.canChangeAddress(order.copy(status = OrderStatus.CONFIRMED)))
        assertFalse(OrderRules.canChangeAddress(order.copy(status = OrderStatus.SHIPPED)))
        assertFalse(OrderRules.canChangeAddress(order.copy(status = OrderStatus.DELIVERED)))
        assertFalse(OrderRules.canChangeAddress(order.copy(status = OrderStatus.CANCELLED)))
    }
}
