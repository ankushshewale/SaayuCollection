package com.saayu.collection

import com.saayu.collection.domain.ContactParsing
import org.junit.Assert.assertEquals
import org.junit.Test

class ContactParsingTest {
    @Test fun normalizesIndianNumbers() {
        assertEquals("9876543210", ContactParsing.normalizeMobile("+91 98765 43210"))
        assertEquals("9876543210", ContactParsing.normalizeMobile("098765-43210"))
        assertEquals("9876543210", ContactParsing.normalizeMobile("(98765) 43210"))
        assertEquals("9876543210", ContactParsing.normalizeMobile("919876543210"))
    }

    @Test fun keepsOtherNumbersAsDigits() {
        assertEquals("442071234567", ContactParsing.normalizeMobile("+44 20 7123 4567"))
        assertEquals("", ContactParsing.normalizeMobile("n/a"))
    }

    @Test fun mobileNumbersComeFirstAndDuplicatesGoAway() {
        val ordered = ContactParsing.orderPhones(
            listOf("022 2345 6789" to 1, "+91 98765 43210" to 2, "98765 43210" to 1, "" to 2),
        )
        assertEquals(listOf("9876543210", "2223456789"), ordered)
    }
}
