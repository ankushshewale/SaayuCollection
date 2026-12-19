package com.saayu.collection

import com.saayu.collection.domain.WhatsAppMarkup
import com.saayu.collection.domain.WhatsAppMarkup.Kind
import com.saayu.collection.domain.WhatsAppMarkup.LinePrefix
import com.saayu.collection.domain.WhatsAppMarkup.Span
import org.junit.Assert.assertEquals
import org.junit.Test

class WhatsAppMarkupTest {
    @Test fun wrapsSelection() {
        val e = WhatsAppMarkup.toggleInline("Soft georgette saree", 5, 14, WhatsAppMarkup.BOLD)
        assertEquals("Soft *georgette* saree", e.text)
        assertEquals("*georgette*", e.text.substring(e.selStart, e.selEnd))
    }

    @Test fun togglingAgainRemovesIt() {
        val first = WhatsAppMarkup.toggleInline("Soft georgette saree", 5, 14, WhatsAppMarkup.BOLD)
        val again = WhatsAppMarkup.toggleInline(first.text, first.selStart, first.selEnd, WhatsAppMarkup.BOLD)
        assertEquals("Soft georgette saree", again.text)
        assertEquals("georgette", again.text.substring(again.selStart, again.selEnd))
    }

    @Test fun removesMarkersAroundAnInnerSelection() {
        val e = WhatsAppMarkup.toggleInline("Soft *georgette* saree", 6, 15, WhatsAppMarkup.BOLD)
        assertEquals("Soft georgette saree", e.text)
    }

    @Test fun noSelectionInsertsPairAndPlacesCursorBetween() {
        val e = WhatsAppMarkup.toggleInline("Hi ", 3, 3, WhatsAppMarkup.ITALIC)
        assertEquals("Hi __", e.text)
        assertEquals(4, e.selStart)
        assertEquals(4, e.selEnd)
    }

    @Test fun spacesStayOutsideTheMarkers() {
        val e = WhatsAppMarkup.toggleInline("a  word  b", 1, 9, WhatsAppMarkup.STRIKE)
        assertEquals("a  ~word~  b", e.text)
    }

    @Test fun eachLineIsWrappedSeparately() {
        val e = WhatsAppMarkup.toggleInline("one\ntwo", 0, 7, WhatsAppMarkup.BOLD)
        assertEquals("*one*\n*two*", e.text)
    }

    @Test fun monospaceWrapsTheWholeBlock() {
        val e = WhatsAppMarkup.toggleInline("one\ntwo", 0, 7, WhatsAppMarkup.MONO)
        assertEquals("```one\ntwo```", e.text)
    }

    @Test fun bulletsAddAndRemove() {
        val added = WhatsAppMarkup.toggleLinePrefix("a\nb\nc", 0, 5, LinePrefix.BULLET)
        assertEquals("- a\n- b\n- c", added.text)
        val removed = WhatsAppMarkup.toggleLinePrefix(added.text, 0, added.text.length, LinePrefix.BULLET)
        assertEquals("a\nb\nc", removed.text)
    }

    @Test fun numbersCountUp() {
        assertEquals("1. a\n2. b", WhatsAppMarkup.toggleLinePrefix("a\nb", 0, 3, LinePrefix.NUMBER).text)
    }

    @Test fun quoteOnlyTouchesTheCursorLine() {
        assertEquals("a\n> b\nc", WhatsAppMarkup.toggleLinePrefix("a\nb\nc", 2, 2, LinePrefix.QUOTE).text)
    }

    @Test fun switchingFromBulletToNumberReplacesThePrefix() {
        assertEquals("1. a", WhatsAppMarkup.toggleLinePrefix("- a", 0, 3, LinePrefix.NUMBER).text)
    }

    @Test fun parsesStylesAndDropsMarkers() {
        val p = WhatsAppMarkup.parse("A *bold* and _italic_ and ~gone~ and ```code```")
        assertEquals("A bold and italic and gone and code", p.text)
        assertEquals(
            listOf(Span(2, 6, Kind.BOLD), Span(11, 17, Kind.ITALIC), Span(22, 26, Kind.STRIKE), Span(31, 35, Kind.MONO)),
            p.spans,
        )
    }

    @Test fun parsesNestedStyles() {
        val p = WhatsAppMarkup.parse("*_both_*")
        assertEquals("both", p.text)
        assertEquals(setOf(Span(0, 4, Kind.BOLD), Span(0, 4, Kind.ITALIC)), p.spans.toSet())
    }

    @Test fun leavesUnmatchedAndSpacedMarkersAlone() {
        assertEquals("2 * 3 = 6 and * alone", WhatsAppMarkup.parse("2 * 3 = 6 and * alone").text)
        assertEquals("snake_case_name", WhatsAppMarkup.parse("snake_case_name").text)
        assertEquals("* not bold *", WhatsAppMarkup.parse("* not bold *").text)
    }
}
