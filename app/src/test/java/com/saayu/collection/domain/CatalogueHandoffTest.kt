package com.saayu.collection.domain

import com.saayu.collection.data.Saree
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CatalogueHandoffTest {
    private val handoff = CatalogueHandoff()
    private val none = CatalogueFilter.Filters()

    private fun item(id: Long, wholesaler: Long, price: Int) =
        CatalogueFilter.Item(Saree(id = id, wholesalerId = wholesaler, name = "Cotton $id", code = "C$id", wholesalePrice = price, margin = 0), emptyList())

    private val items = listOf(item(1, 10, 500), item(2, 20, 500), item(3, 10, 900))

    private fun shown(f: CatalogueFilter.Filters) =
        items.filter { CatalogueFilter.matches(it, f, LocalDate.of(2026, 12, 24), ZoneId.of("UTC")) }.map { it.saree.id }

    @Test
    fun startsOnHomesWholesaler() {
        val f = handoff.apply(none, 10)
        assertEquals(10L, f.wholesalerId)
        assertEquals(listOf(1L, 3L), shown(f))
    }

    @Test
    fun allWholesalersShowsAll() {
        val f = handoff.apply(none.copy(wholesalerId = 10), 0)
        assertEquals(listOf(1L, 2L, 3L), shown(f))
    }

    @Test
    fun switchingOnHomeAppliesWhenTheCatalogueIsOpenedAgain() {
        var f = handoff.apply(none, 10)
        handoff.onHomeShown()
        f = handoff.apply(f, 20)
        assertEquals(listOf(2L), shown(f))
        handoff.onHomeShown()
        assertEquals(listOf(1L, 2L, 3L), shown(handoff.apply(f, 0)))
    }

    @Test
    fun aChoiceMadeInTheCatalogueStaysUntilHomeIsSeen() {
        val chosen = handoff.apply(none, 10).copy(wholesalerId = 20)
        assertEquals(20L, handoff.apply(chosen, 10).wholesalerId)
        handoff.onHomeShown()
        assertEquals(10L, handoff.apply(chosen, 10).wholesalerId)
    }

    @Test
    fun otherFiltersAreKept() {
        val before = none.copy(query = "cotton", types = setOf("Cotton"), maxPrice = "600")
        val f = handoff.apply(before, 10)
        assertEquals(before.copy(wholesalerId = 10), f)
        assertEquals(listOf(1L), shown(f))
    }
}
