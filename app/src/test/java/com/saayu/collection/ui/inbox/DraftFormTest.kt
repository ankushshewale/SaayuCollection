package com.saayu.collection.ui.inbox

import com.saayu.collection.data.InboxDraft
import com.saayu.collection.data.InboxState
import com.saayu.collection.data.Wholesaler
import org.junit.Assert.assertEquals
import org.junit.Test

/** The margin shown on the phone's draft screen. */
class DraftFormTest {
    private val wholesalers = listOf(
        Wholesaler(id = 1, name = "Usual", defaultMargin = 200),
        Wholesaler(id = 2, name = "At cost", defaultMargin = 0),
        Wholesaler(id = 3, name = "Other", defaultMargin = 350),
    )

    private fun shown(wholesaler: Long, margin: Int?, state: InboxState = InboxState.COLLECTING) =
        DraftForm.of(InboxDraft(state = state, wholesalerId = wholesaler, wholesalePrice = 1200, margin = margin), emptyList())
            .withDefaultMargin(wholesalers)

    @Test fun anUnsetMarginShowsTheWholesalersDefault() {
        assertEquals("200", shown(1, null).margin)
        assertEquals(200, shown(1, null).fields().margin)
    }

    @Test fun aDefaultOfZeroShowsZeroNotBlank() {
        assertEquals("0", shown(2, null).margin)
        assertEquals(0, shown(2, null).fields().margin)
    }

    @Test fun noWholesalerMeansNoMargin() {
        assertEquals("", shown(0, null).margin)
        assertEquals(null, shown(0, null).fields().margin)
    }

    @Test fun aSavedMarginIsKeptEvenZero() {
        assertEquals("150", shown(1, 150).margin)
        assertEquals("0", shown(1, 0).margin)
        assertEquals("150", shown(1, 150).copy(wholesalerId = 3).withDefaultMargin(wholesalers).margin)
    }

    @Test fun theDefaultFollowsTheWholesalerUntilAMarginIsTyped() {
        val picked = shown(0, null).copy(wholesalerId = 1).withDefaultMargin(wholesalers)
        assertEquals("200", picked.margin)
        assertEquals("350", picked.copy(wholesalerId = 3).withDefaultMargin(wholesalers).margin)
        val typed = picked.copy(margin = "275", marginIsDefault = false)
        assertEquals("275", typed.copy(wholesalerId = 3).withDefaultMargin(wholesalers).margin)
        val cleared = picked.copy(margin = "", marginIsDefault = false)
        assertEquals("", cleared.withDefaultMargin(wholesalers).margin)
    }

    @Test fun anAddedDraftIsNotFilledIn() {
        assertEquals("", shown(1, null, InboxState.ADDED).margin)
    }
}
