package com.saayu.collection

import com.saayu.collection.domain.CartRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CartRulesTest {
    @Test fun sameSareeAndColorAddsUpQuantity() {
        assertEquals(3, CartRules.mergedQuantity(1, 2))
    }

    @Test fun quantityStaysBetweenOneAndNinetyNine() {
        assertEquals(99, CartRules.mergedQuantity(98, 5))
        assertEquals(1, CartRules.clampQuantity(0))
    }

    @Test fun cartAcceptsOneWholesalerOnly() {
        assertTrue(CartRules.sameWholesaler(null, 7))
        assertTrue(CartRules.sameWholesaler(7, 7))
        assertFalse(CartRules.sameWholesaler(7, 8))
    }

    @Test fun totalIsPriceTimesQuantity() {
        assertEquals(3700, CartRules.total(listOf(1500 to 2, 700 to 1)))
    }
}
