package com.saayu.collection

import com.saayu.collection.domain.SareeColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SareeColorsTest {
    @Test fun aboutThirtyNames() {
        assertTrue(SareeColors.all.size in 28..36)
        assertEquals(SareeColors.all.size, SareeColors.all.map { it.name }.toSet().size)
    }

    @Test fun exactHexMapsToItself() {
        SareeColors.all.forEach { assertEquals(it.name, SareeColors.nearest(it.hex).name) }
    }

    @Test fun nearbyShadesMapToExpectedNames() {
        assertEquals("Teal", SareeColors.nearest(0x13727A).name)
        assertEquals("Mustard", SareeColors.nearest(0xE8AE4A).name)
        assertEquals("Black", SareeColors.nearest(0x050505).name)
        assertEquals("Navy Blue", SareeColors.nearest(0x1A2A60).name)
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
