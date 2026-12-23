package com.saayu.collection

import com.saayu.collection.domain.LabelRead
import com.saayu.collection.domain.LabelRegion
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

    private val anjani = "SHREE\nANJNI\nCOURIER SERVICES (P) LTD.\nA/C\n1000000017\nMARKET AREA\nPH: 9000000009"
    private val address = "Name: Asha Testwala\nMobile: 9000000001\nPin code: 411999\nFrom - saayu's\ncollection\n9000008888"

    @Test fun theSendersNumberNeverStopsTheDocketBeingOffered() {
        val f = facts(emptyList(), "$anjani\n$address")
        assertEquals("1000000017", f.textValue)
        assertEquals("", f.docket)
        assertEquals(ParcelLabel.ANJANI, f.courier)
    }

    @Test fun aBarcodeWithThePrintedNumberIsFilledInDespiteOtherNumbers() {
        val f = facts(listOf("1000000017"), "$anjani\n$address")
        assertEquals("1000000017", f.docket)
        assertEquals("1000000017", f.textValue)
    }

    @Test fun whatIsPrintedBesideTheBarcodeWinsOverOtherNumbers() {
        val f = ParcelLabel.facts(LabelRead(emptyList(), "1000000017\n9000008888", listOf("1000000017")), emptySet())
        assertEquals("1000000017", f.textValue)
        assertEquals("", f.docket)
    }

    @Test fun aLogoOrTheCourierLineAloneDoesNotNameTheCourier() {
        assertEquals("", facts(emptyList(), "SHREE MARUTI COURIER SERVICES").courier)
        assertEquals("", facts(emptyList(), "Name: Anjan Das").courier)
    }

    @Test fun aFailedIndiaPostCheckDigitIsOfferedNotFilledIn() {
        val good = facts(listOf("EE123456785IN"), "EE123456785IN")
        assertEquals("EE123456785IN", good.docket)
        assertEquals(ParcelLabel.INDIA_POST, good.courier)
        val bad = facts(listOf("EE123456789IN"), "EE123456789IN")
        assertEquals("", bad.docket)
        assertEquals("EE123456789IN", bad.barcodeValue)
        assertEquals("", facts(listOf("EE123456789IN"), "").docket)
    }

    @Test fun aBarcodeAloneThatFitsIsFilledInAndLeadingZerosStay() {
        val f = facts(listOf("0000000017"), "SHREE ANJANI")
        assertEquals("0000000017", f.docket)
        assertEquals("", f.textValue)
    }

    @Test fun theChosenCourierDecidesWhatCanBeADocket() {
        assertEquals("", ParcelLabel.facts(LabelRead(listOf("1000000017"), "1000000017"), emptySet(), "DTDC").docket)
        assertEquals("", ParcelLabel.facts(LabelRead(emptyList(), "1000000017"), emptySet(), ParcelLabel.INDIA_POST).textValue)
    }

    @Test fun thePartInViewIsFoundWhenZoomedMovedAndTurned() {
        fun show(r: LabelRegion) = listOf(r.left, r.top, r.right, r.bottom).map { "%.3f".format(it) }
        fun view(scale: Float, turns: Int, dx: Float = 0f, dy: Float = 0f) = show(LabelRegion.visible(200f, 200f, 100f, 200f, scale, turns, dx, dy)!!)
        val all = show(LabelRegion(0f, 0f, 1f, 1f))
        assertEquals(all, view(1f, 0))
        // Twice as large: the middle half of the height, and all of the width of the tall photo.
        assertEquals(show(LabelRegion(0f, 0.25f, 1f, 0.75f)), view(2f, 0))
        // Dragged down, so more of the top is seen.
        assertEquals(show(LabelRegion(0f, 0f, 1f, 0.5f)), view(2f, 0, dy = 100f))
        // A quarter turn clockwise puts the photo's top on the right; dragging left shows it.
        assertEquals(show(LabelRegion(0f, 0f, 1f, 0.5f)), view(2f, 1, dx = -100f))
        assertNull(LabelRegion.visible(200f, 200f, 100f, 200f, 4f, 0, 2000f, 0f))
    }

    @Test fun aZeroReadAsTheLetterOIsOnlyOffered() {
        val f = facts(emptyList(), "SHREE ANJANI\n1OO0O0OO33")
        assertEquals("", f.docket)
        assertEquals("1000000033", f.textValue)
        assertEquals("", facts(emptyList(), "SHREE ANJANI\nOOOOOOOOOO").textValue)
    }
}
