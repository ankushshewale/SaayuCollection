package com.saayu.collection

import com.saayu.collection.domain.SareeColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SareeColorsTest {
    @Test fun namesAreUnique() {
        assertTrue(SareeColors.detectable.size in 40..60)
        assertEquals(SareeColors.all.size, SareeColors.all.map { it.name }.toSet().size)
    }

    @Test fun exactHexMapsToItself() {
        SareeColors.detectable.forEach { assertEquals(it.name, SareeColors.nearest(it.hex).name) }
    }

    @Test fun nearbyShadesMapToExpectedNames() {
        assertEquals("Turquoise", SareeColors.nearest(0x13727A).name)
        assertEquals("Black", SareeColors.nearest(0x050505).name)
        assertEquals("Navy Blue", SareeColors.nearest(0x14182E).name)
    }

    /** A folded saree: black and magenta pallu on top, the body below with a gold border and some buttis. */
    private fun photo(body: Int, border: Int = 0xC9A227): Triple<IntArray, Int, Int> {
        val w = 100; val h = 200
        val px = IntArray(w * h) { 0xE8E4DC } // wall
        for (y in 0 until h) for (x in 0 until w) {
            px[y * w + x] = when {
                y < 100 -> if (x < 50) 0x111111 else 0xB0147E // pallu
                y in 108..185 && x in 8..92 -> if (y > 178) border else if ((x + y) % 23 == 0) border else body
                else -> px[y * w + x]
            }
        }
        return Triple(px, w, h)
    }

    @Test fun oneColorFromTheBodyNotThePalluOrBackground() {
        val (px, w, h) = photo(0xA80000)
        assertEquals("Red", SareeColors.bodyColor(px, w, h).name)
        val (px2, w2, h2) = photo(0x121527)
        assertEquals("Navy Blue", SareeColors.bodyColor(px2, w2, h2).name)
    }

    @Test fun photoColorsMeasuredOnRealSarees() {
        // Medians read from real photos of the wholesaler's sarees (body area), with the name they should get.
        mapOf(
            0xA80000 to "Red", 0x054B15 to "Emerald Green", 0x894800 to "Mustard Brown",
            0x9C8601 to "Lime Green", 0x504B75 to "Lavender Blue", 0xED7A00 to "Marigold Orange", 0x002667 to "Royal Blue",
            0x464701 to "Olive Green", 0x337202 to "Parrot Green", 0x407557 to "Sage Green", 0x00859C to "Sky Blue",
            0xDFD9D1 to "Off White", 0x25191A to "Coffee Brown", 0x3C4D51 to "Slate Grey", 0xDCCB7B to "Pastel Yellow",
        ).forEach { (rgb, name) -> assertEquals(name, SareeColors.nearest(rgb).name) }
    }

    @Test fun lookupByNameIgnoresCase() {
        assertNotNull(SareeColors.byName(" peacock green "))
        assertEquals(null, SareeColors.byName("Not a color"))
    }

    @Test fun hexRoundTrip() {
        assertEquals("#0F6B73", SareeColors.hexString(0x0F6B73))
        assertEquals(0x0F6B73, SareeColors.parseHex("#0F6B73"))
    }
}
