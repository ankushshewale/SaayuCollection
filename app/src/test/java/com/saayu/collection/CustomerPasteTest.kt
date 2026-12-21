package com.saayu.collection

import com.saayu.collection.domain.CustomerPaste
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomerPasteTest {
    @Test fun readsTheStandardFormat() {
        val p = CustomerPaste.parse(
            "Name: Meera Joshi\nMobile. No: 98765 43210\nAddress: B-702, Lotus Heights, Andheri East\nTaluka: Andheri\nDistrict: Mumbai Suburban\nState: Maharashtra\nPin code : 400069",
        )
        assertEquals("Meera Joshi", p.name)
        assertEquals("9876543210", p.mobile)
        assertEquals("B-702, Lotus Heights, Andheri East", p.address)
        assertEquals("Andheri", p.taluka)
        assertEquals("Mumbai Suburban", p.district)
        assertEquals("Maharashtra", p.state)
        assertEquals("400069", p.pincode)
    }

    @Test fun mobileDropsCountryCodeAndSymbols() {
        assertEquals("9876543210", CustomerPaste.parse("Mobile No: +91 98765-43210").mobile)
        assertEquals("9876543210", CustomerPaste.parse("Mobile. No: 09876543210").mobile)
    }

    @Test fun addressCanRunOverSeveralLines() {
        val p = CustomerPaste.parse("Name: A\nAddress: Flat 4\nNear Bus Stand\nKagal\nTaluka: Kagal")
        assertEquals("Flat 4, Near Bus Stand, Kagal", p.address)
        assertEquals("Kagal", p.taluka)
    }

    @Test fun emptyValuesAndOtherTextAreIgnored() {
        val p = CustomerPaste.parse("Hello!\nName:\nMobile. No:\nAddress:\nTaluka:\nDistrict:\nState:\nPin code :")
        assertFalse(p.found)
        assertTrue(CustomerPaste.parse("Name: X").found)
    }

    @Test fun keysAreCaseAndSpacingTolerant() {
        val p = CustomerPaste.parse("NAME : Sunita\nmobile no.: 9000000001\nPINCODE: 416 216")
        assertEquals("Sunita", p.name)
        assertEquals("9000000001", p.mobile)
        assertEquals("416216", p.pincode)
    }
}
