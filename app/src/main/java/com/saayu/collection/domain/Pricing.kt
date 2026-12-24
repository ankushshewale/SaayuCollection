package com.saayu.collection.domain

import java.util.Locale

object Pricing {
    fun sellingPrice(wholesale: Int, margin: Int): Int = wholesale + margin

    fun rupees(amount: Int): String =
        (if (amount < 0) "\u2212" else "") + "\u20B9" + String.format(Locale("en", "IN"), "%,d", kotlin.math.abs(amount))
}
