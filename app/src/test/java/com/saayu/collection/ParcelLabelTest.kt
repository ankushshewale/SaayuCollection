package com.saayu.collection

import com.saayu.collection.domain.LabelRead
import com.saayu.collection.domain.MatchOrder
import com.saayu.collection.domain.ParcelLabel
import com.saayu.collection.domain.ParcelMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ParcelLabelTest {
    private val phones = setOf("9000000001", "9000009999")
    private fun facts(barcodes: List<String>, text: String) = ParcelLabel.facts(LabelRead(barcodes, text), phones)

    @Test fun barcodeAndTextAgreeAndLeadingZerosStay() {
        val f = facts(listOf("0012345678"), "SHREE ANJANI COURIER\n0012345678\nPh 9000000001")
        assertEquals("0012345678", f.docket)
        assertEquals("0012345678", f.textValue)
        assertEquals(ParcelLabel.ANJANI, f.courier)
    }

    @Test fun aPhoneNumberIsNeverTheDocket() {
        assertEquals("", facts(emptyList(), "Ph 9000000001\nFrom Example 9000009999\nMobile: 9876543210").docket)
        assertEquals("1000000017", facts(listOf("1000000017"), "9000000001\n1000000017").docket)
    }

    @Test fun disagreementLeavesTheDocketEmpty() {
        val f = facts(listOf("1000000071"), "SHREE ANJANI\n1000000077")
        assertEquals("", f.docket)
        assertEquals("1000000071", f.barcodeValue)
        assertEquals("1000000077", f.textValue)
    }

    @Test fun indiaPostArticleWithSpacesAndItsCheckDigit() {
        val f = facts(listOf("EE123456785IN"), "INDIA POST\nEE 123 456 785 IN")
        assertEquals("EE123456785IN", f.docket)
        assertEquals("EE123456785IN", f.textValue)
        assertEquals(ParcelLabel.INDIA_POST, f.courier)
        assertNull(ParcelLabel.formatNote(f.courier, f.docket))
        assertNotNull(ParcelLabel.formatNote(f.courier, "EE123456789IN"))
        assertNotNull(ParcelLabel.formatNote(ParcelLabel.ANJANI, "12345"))
    }

    @Test fun trackingLinksOnlyForTheTwoCouriers() {
        assertEquals("https://shreeanjani.co.in/tracking/?awb=0012345678", ParcelLabel.trackingUrl(ParcelLabel.ANJANI, "0012345678"))
        assertEquals("https://www.indiapost.gov.in/", ParcelLabel.trackingUrl(ParcelLabel.INDIA_POST, "EE123456785IN"))
        assertNull(ParcelLabel.trackingUrl("DTDC", "D1"))
    }

    private val asha = MatchOrder(1, "Asha Testwala", "9000000001", "411999")
    private val meera = MatchOrder(2, "Meera Example", "9000000002", "422999")
    private val meeraAgain = MatchOrder(3, "Meera Example", "9000000002", "422999")

    @Test fun oneClearMatchIsPreselected() {
        val c = ParcelMatch.candidates("TO\nAsha Testwala\nPIN 411999 Ph 90000 00001", listOf(asha, meera))
        assertEquals(1L, c.single().orderId)
        assertEquals("Name, phone and PIN match", c.single().why)
        assertEquals(1L, ParcelMatch.preselect(c))
    }

    @Test fun twoOrdersForOneCustomerAreNeverPreselected() {
        val c = ParcelMatch.candidates("Meera Example 422999 9000000002", listOf(asha, meera, meeraAgain))
        assertEquals(listOf(2L, 3L), c.map { it.orderId })
        assertNull(ParcelMatch.preselect(c))
    }

    @Test fun aPhoneAloneIsShownButNotPreselectedAndAPinAloneIsNothing() {
        val c = ParcelMatch.candidates("9000000001", listOf(asha))
        assertEquals("Phone matches", c.single().why)
        assertNull(ParcelMatch.preselect(c))
        assertEquals(0, ParcelMatch.candidates("411999", listOf(asha)).size)
        assertEquals(0, ParcelMatch.candidates("", listOf(asha)).size)
    }

    @Test fun aPhoneAndPinOnOneLineAreBothRead() {
        listOf("9000000002 422999", "422 999 +91 90000 00002", "Ph 90000-00002, 422999").forEach { line ->
            assertEquals(line, "Phone and PIN match", ParcelMatch.candidates(line, listOf(meera)).single().why)
        }
    }

    @Test fun aShortMisreadBarcodeIsNotConfirmedByALongerNumber() {
        val f = facts(listOf("10000000"), "SHREE ANJANI COURIER\n1000000083")
        assertEquals("", f.docket)
        assertEquals("1000000083", f.textValue)
    }

    @Test fun aBarcodeAloneThatDoesNotFitTheCourierIsNotFilledIn() {
        assertEquals("", facts(listOf("10000025"), "SHREE ANJANI COURIER").docket)
    }
}
