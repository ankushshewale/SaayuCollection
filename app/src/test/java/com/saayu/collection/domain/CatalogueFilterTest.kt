package com.saayu.collection.domain

import com.saayu.collection.data.Saree
import com.saayu.collection.data.SareeStatus
import com.saayu.collection.domain.CatalogueFilter.Added
import com.saayu.collection.domain.CatalogueFilter.Filters
import com.saayu.collection.domain.CatalogueFilter.Item
import com.saayu.collection.domain.CatalogueFilter.Part
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CatalogueFilterTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 23)

    private fun at(day: LocalDate, hour: Int = 12) = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun item(
        name: String = "Paithani Silk", price: Int = 1000, colors: List<String> = listOf("Rani Pink"),
        status: SareeStatus = SareeStatus.AVAILABLE, wholesaler: Long = 1, createdAt: Long = at(today), code: String = "VK1",
    ) = Item(Saree(wholesalerId = wholesaler, name = name, code = code, wholesalePrice = price - 100, margin = 100, status = status, createdAt = createdAt), colors)

    private fun passes(i: Item, f: Filters) = CatalogueFilter.matches(i, f, today, zone)

    @Test fun typesAreWholeWordsFromTheName() {
        assertEquals(listOf("Paithani", "Silk"), CatalogueFilter.types("Soft PAITHANI silk saree"))
        assertEquals(listOf("Kanjivaram"), CatalogueFilter.types("Kanjeevaram special"))
        assertEquals(listOf("Other"), CatalogueFilter.types("Silky party wear"))
        assertEquals(listOf("Other"), CatalogueFilter.types("Kotak design"))
    }

    @Test fun colorKeysIgnoreNumbersAndCase() {
        assertEquals(listOf("Pink", "Rani Pink"), CatalogueFilter.colorKeys(listOf("rani pink 2")))
        assertEquals(listOf("Pink", "Gold", "Rose Gold With Rani Pink Border"), CatalogueFilter.colorKeys(listOf("Rose Gold with Rani Pink Border")))
        assertEquals(listOf(CatalogueFilter.NO_COLOR), CatalogueFilter.colorKeys(emptyList()))
        assertFalse("Red" in CatalogueFilter.colorKeys(listOf("Coloured")))
    }

    @Test fun anyWithinAFilterAllAcrossFilters() {
        val pink = item()
        assertTrue(passes(pink, Filters(colors = setOf("Blue", "Pink"), types = setOf("Silk"))))
        assertFalse(passes(pink, Filters(colors = setOf("Pink"), types = setOf("Cotton"))))
        assertFalse(passes(pink, Filters(colors = setOf("Pink"), wholesalerId = 2)))
    }

    @Test fun searchLooksAtNameCodeAndColor() {
        for (q in listOf("paith", "vk1", "rani")) assertTrue(q, passes(item(), Filters(query = q)))
        assertFalse(passes(item(), Filters(query = "green")))
    }

    @Test fun priceIsInclusiveAndAWrongRangeIsNotApplied() {
        val s = item(price = 1000)
        assertTrue(passes(s, Filters(minPrice = "1000", maxPrice = "1000")))
        assertFalse(passes(s, Filters(minPrice = "1001")))
        assertFalse(passes(s, Filters(maxPrice = "999")))
        val wrong = Filters(minPrice = "2000", maxPrice = "500")
        assertTrue(wrong.priceWrong)
        assertFalse(wrong.isOn(Part.PRICE))
        assertTrue(passes(s, wrong))
    }

    @Test fun addedDatesIncludeBothEnds() {
        val sixAgo = item(createdAt = at(today.minusDays(6), 0))
        val sevenAgo = item(createdAt = at(today.minusDays(7), 23))
        assertTrue(passes(sixAgo, Filters(added = Added.WEEK)))
        assertFalse(passes(sevenAgo, Filters(added = Added.WEEK)))
        assertFalse(passes(sixAgo, Filters(added = Added.TODAY)))
        val day = today.minusDays(7)
        assertTrue(passes(sevenAgo, Filters(added = Added.CUSTOM, from = day, to = day)))
        assertTrue(passes(sevenAgo, Filters(added = Added.CUSTOM, from = today, to = day)))
    }

    @Test fun aSareeWithoutADateIsHiddenOnlyWhileADateIsChosen() {
        val none = item(createdAt = 0)
        assertTrue(passes(none, Filters()))
        assertTrue(passes(none, Filters(added = Added.CUSTOM)))
        assertFalse(passes(none, Filters(added = Added.MONTH)))
    }

    @Test fun skipLeavesOneFilterOutForCounts() {
        val f = Filters(colors = setOf("Green"), types = setOf("Cotton"))
        assertFalse(CatalogueFilter.matches(item(), f, today, zone, Part.COLOR))
        assertTrue(CatalogueFilter.matches(item(), Filters(colors = setOf("Green")), today, zone, Part.COLOR))
        assertFalse(CatalogueFilter.matches(item(), f, today, zone, Part.TYPE))
    }
}
