package com.saayu.collection

import com.saayu.collection.domain.CustomerPaste
import com.saayu.collection.domain.PasteField
import com.saayu.collection.domain.PastedCustomer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Made-up messages only. */
class SmartPasteTest {
    private fun read(text: String) = CustomerPaste.parse(text)
    private fun PastedCustomer.offered(field: PasteField) = suggestions.filter { it.field == field }.map { it.value }

    @Test fun theUnlabelledSampleKeepsTheAddressAndOnlySuggests() {
        val p = read("Demo Customer\n\n90000 00000\n\nSample Colony lane no 14 Demo Nagar Sample Village Taluka Demo District 000000")
        assertEquals("Demo Customer", p.name)
        assertEquals("9000000000", p.mobile)
        assertEquals("Sample Colony lane no 14 Demo Nagar Sample Village Taluka Demo District 000000", p.address)
        assertEquals("", p.taluka + p.district + p.state + p.pincode)
        assertEquals(listOf("Demo"), p.offered(PasteField.TALUKA))
        assertTrue(p.offered(PasteField.DISTRICT).isEmpty())
        assertTrue(p.notes.any { "000000" in it })
    }

    @Test fun reorderedLabelsAndTwoNumbers() {
        val p = read("Pin 411001, Dist Pune, Tal Haveli, Demo Nagar lane 2, Mob +91 90000 00000 / 80000 00000, Demo Customer")
        assertEquals("9000000000", p.mobile)
        assertEquals("Haveli", p.taluka)
        assertEquals("Pune", p.district)
        assertEquals("411001", p.pincode)
        assertEquals("", p.state)
        assertEquals("Demo Nagar lane 2, Demo Customer", p.address)
        assertEquals(listOf("Demo Customer"), p.offered(PasteField.NAME))
        assertEquals(listOf("8000000000"), p.offered(PasteField.MOBILE))
        assertEquals(listOf("8000000000"), p.offered(PasteField.ADD_TO_ADDRESS))
    }

    @Test fun maharashtraLocalityStrings() {
        val p = read("Demo Customer\nAt post Demo Wadi Tal Haveli Dist Pune 412207\n9000000001")
        assertEquals("At post Demo Wadi", p.address)
        assertEquals("Haveli", p.taluka)
        assertEquals("Pune", p.district)
        assertEquals("412207", p.pincode)
        assertEquals("", p.state)

        val q = read("Demo Wadi, Haveli, Pune - 412207, Maharashtra")
        assertEquals("Demo Wadi, Haveli, Pune", q.address)
        assertEquals("Maharashtra", q.state)
        assertEquals("", q.taluka + q.district)
        assertEquals(listOf("Haveli"), q.offered(PasteField.TALUKA))
        assertEquals(listOf("Pune"), q.offered(PasteField.DISTRICT))

        val r = read("Demo Nagar road Haveli Taluka")
        assertEquals("Demo Nagar road Haveli Taluka", r.address)
        assertEquals(listOf("Haveli"), r.offered(PasteField.TALUKA))
    }

    @Test fun marathiLabelsAndDigits() {
        val p = read("नाव: नमुना ग्राहक\nमो. ९०००० ०००००\nपत्ता: नमुना वाडी\nता. हवेली\nजि. पुणे\nपिन कोड: ४११००१")
        assertEquals("नमुना ग्राहक", p.name)
        assertEquals("9000000000", p.mobile)
        assertEquals("नमुना वाडी", p.address)
        assertEquals("हवेली", p.taluka)
        assertEquals("पुणे", p.district)
        assertEquals("411001", p.pincode)
    }

    @Test fun otherStatesAndNoStateIsAssumed() {
        val p = read("Demo Customer, 8000000000, 12 Demo Road, Bengaluru, Karnataka 560001")
        assertEquals("Karnataka", p.state)
        assertEquals("560001", p.pincode)
        assertEquals("12 Demo Road, Bengaluru", p.address)
        assertEquals("", read("Demo Customer\n9000000000\n12 Demo Road Pune 411001").state)
        assertEquals("Bank of Maharashtra", read("Name: A B\nAddress: Bank of Maharashtra").address)
    }

    @Test fun partlyLabelled() {
        val p = read("Demo Customer\nMobile 9000000000\nFlat 4 Demo Society\nNear Demo Temple\nDist: Mumbai Suburban\nPincode 400069")
        assertEquals("Demo Customer", p.name)
        assertEquals("Flat 4 Demo Society, Near Demo Temple", p.address)
        assertEquals("Mumbai Suburban", p.district)
        assertEquals("400069", p.pincode)
        val q = read("Name: Demo Customer Mobile: 9000000000 Village: Demo Gaon")
        assertEquals("Demo Customer", q.name)
        assertEquals("Demo Gaon", q.city)
        val r = read("Taluka:\nDemo Khurd Village\nDistrict:\nPune")
        assertEquals("Demo Khurd Village", r.taluka)
        assertEquals("Pune", r.district)
    }

    @Test fun nothingAmbiguousBecomesAPhoneOrAPin() {
        val p = read("Demo Road\nConsumer 1234567890\nPlot 500001 Demo Nagar")
        assertEquals("", p.mobile)
        assertEquals("", p.pincode)
        assertEquals("Demo Road, Consumer 1234567890, Plot 500001 Demo Nagar", p.address)
        assertEquals("State Bank colony, District Court Road", read("State Bank colony\nDistrict Court Road").address)
        assertEquals("", read("State Bank colony\nDistrict Court Road").district)
    }

    @Test fun otherTextIsLeftAlone() {
        assertFalse(read("hello").found)
        assertFalse(read("Please send the blue one tomorrow").found)
        assertFalse(read("").found)
    }

    @Test fun everyWordAndNumberEndsUpSomewhere() {
        val samples = listOf(
            "Demo Customer\n90000 00000\nSample Colony lane no 14 Taluka Demo District 000000",
            "Flat 7, Demo Heights, Tal Haveli Dist Pune 411001, Ph 9000000000, alt 8000000000",
            "12 Demo Road Pune Maharashtra 411001 Demo Customer",
            "Demo Wadi Taluka Demo Khurd District Demo Nagar Road 411001",
        )
        for (s in samples) {
            val p = read(s)
            val kept = (listOf(p.name, p.mobile, p.address, p.city, p.taluka, p.district, p.state, p.pincode) + p.suggestions.map { it.value } + p.notes)
                .joinToString(" ").lowercase()
            val given = s.replace(Regex("(\\d{5}) (\\d{5})"), "$1$2").lowercase().split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { it.isNotEmpty() && it !in setOf("tal", "taluka", "dist", "district", "ph", "alt", "pin") }
            for (word in given) assertTrue("$word lost from: $s -> $kept", word in kept)
        }
    }

    @Test fun onlyEmptyFieldsAreFilled() {
        val current = PastedCustomer(name = "Typed Name", mobile = "9111111111")
        val review = CustomerPaste.review(current, read("Name: Other Name\nMobile: 9000000000\nAddress: 1 Demo Road\nPin: 411001"))
        assertEquals("Typed Name", review.values.name)
        assertEquals("9111111111", review.values.mobile)
        assertEquals("1 Demo Road", review.values.address)
        assertEquals("411001", review.values.pincode)
        val chip = review.chips.first { it.field == PasteField.MOBILE }
        val (after, back) = CustomerPaste.use(review.values, chip)
        assertEquals("9000000000", after.mobile)
        assertEquals("9111111111", back?.value)
    }
}
