package com.saayu.collection.domain

import com.saayu.collection.data.Customer
import com.saayu.collection.data.CustomerAddress
import com.saayu.collection.data.SareeOrder

/** Where an order is delivered and who receives it, as saved on the order when it was placed. */
data class Delivery(val label: String, val name: String, val mobile: String, val address: String)

fun SareeOrder.delivery(customer: Customer?) = Delivery(
    label = shipLabel,
    name = shipName.ifBlank { customer?.name.orEmpty() },
    mobile = shipMobile.ifBlank { customer?.mobile.orEmpty() },
    address = shipAddress,
)

/** Copies an address onto an order. The copy stays as it was even if the address is edited later. */
fun SareeOrder.shippedTo(a: CustomerAddress, customer: Customer?) = copy(
    addressId = a.id, shipLabel = a.label,
    shipName = a.receiverName.ifBlank { customer?.name.orEmpty() },
    shipMobile = a.receiverMobile.ifBlank { customer?.mobile.orEmpty() },
    shipAddress = a.text,
)
