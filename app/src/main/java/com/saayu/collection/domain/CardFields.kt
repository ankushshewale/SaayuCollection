package com.saayu.collection.domain

/** Which details are printed under the photo on a shared label card. */
data class CardFields(
    val name: Boolean = true,
    val code: Boolean = true,
    val color: Boolean = true,
    val customerName: Boolean = false,
    val contact: Boolean = false,
    val address: Boolean = false,
    /** How many sarees of this kind the order has. Offered on order cards only. */
    val quantity: Boolean = false,
    /** The price of the saree: the wholesaler's price on its card, the customer's on hers. Order cards only. */
    val price: Boolean = false,
) {
    /** Saved as bits so the choice can be remembered in the settings. */
    fun toBits(): Int =
        (if (name) 1 else 0) or (if (code) 2 else 0) or (if (color) 4 else 0) or
            (if (customerName) 8 else 0) or (if (contact) 16 else 0) or (if (address) 32 else 0) or (if (quantity) 64 else 0) or (if (price) 128 else 0)

    /** True when at least one detail is chosen. */
    val any: Boolean get() = toBits() != 0

    companion object {
        fun fromBits(bits: Int) = CardFields(
            name = bits and 1 != 0, code = bits and 2 != 0, color = bits and 4 != 0,
            customerName = bits and 8 != 0, contact = bits and 16 != 0, address = bits and 32 != 0, quantity = bits and 64 != 0, price = bits and 128 != 0,
        )

        /** Cards of a saree: name, code and color. */
        val SAREE = CardFields()

        /** Order card for the customer: what she ordered and where it goes. Her own number is left off. */
        val ORDER_CUSTOMER = CardFields(customerName = true, address = true, quantity = true)

        /** Order card for the wholesaler: everything it needs to ship the parcel. */
        val ORDER_WHOLESALER = CardFields(customerName = true, contact = true, address = true, quantity = true, price = true)
    }
}
