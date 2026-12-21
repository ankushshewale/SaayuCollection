package com.saayu.collection.domain

import com.saayu.collection.data.Customer
import com.saayu.collection.data.CustomerAddress
import com.saayu.collection.data.SareeOrder

/** Where an order is delivered and who receives it, as saved on the order when it was placed. */
data class Delivery(
    val label: String, val name: String, val mobile: String, val address: String,
    val street: String = "", val taluka: String = "", val district: String = "", val state: String = "", val pincode: String = "",
)

fun SareeOrder.delivery(customer: Customer?) = Delivery(
    label = shipLabel,
    name = shipName.ifBlank { customer?.name.orEmpty() },
    mobile = shipMobile.ifBlank { customer?.mobile.orEmpty() },
    address = shipAddress,
    // Orders from before the parts were saved show the whole address as one line.
    street = if (shipStreet.isBlank() && shipTaluka.isBlank() && shipDistrict.isBlank() && shipState.isBlank() && shipPincode.isBlank()) shipAddress else shipStreet,
    taluka = shipTaluka, district = shipDistrict, state = shipState, pincode = shipPincode,
)

/** Copies an address onto an order. The copy stays as it was even if the address is edited later. */
fun SareeOrder.shippedTo(a: CustomerAddress, customer: Customer?) = copy(
    addressId = a.id, shipLabel = a.label,
    shipName = a.receiverName.ifBlank { customer?.name.orEmpty() },
    shipMobile = a.receiverMobile.ifBlank { customer?.mobile.orEmpty() },
    shipAddress = a.text,
    shipStreet = listOf(a.address, a.city).filter { it.isNotBlank() }.joinToString(", "),
    shipTaluka = a.taluka, shipDistrict = a.district, shipState = a.state, shipPincode = a.pincode,
)
