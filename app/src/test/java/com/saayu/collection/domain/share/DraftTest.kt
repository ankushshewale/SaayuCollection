package com.saayu.collection.domain.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftTest {
    @Test fun typedWordsStayWhenTheTicksChange() {
        val d = Draft().type("hello there", "hello")
        assertTrue(d.unsent)
        assertFalse(d.stale("hello"))
        assertTrue(d.stale("hello, new"))
        assertEquals("hello there", d.text("hello, new"))
        assertFalse(d.keep("hello, new").stale("hello, new"))
        val used = d.useNew()
        assertEquals("hello, new", used.text("hello, new"))
        assertFalse(used.unsent)
        assertEquals("hello there", used.undoUseNew("hello, new").text("hello, new"))
    }

    @Test fun copyOrShareEndsTheWarningUntilTypedAgain() {
        val d = Draft().type("mine", "built").markSent("mine")
        assertFalse(d.unsent)
        assertTrue(d.type("mine!", "built").unsent)
    }

    @Test fun typingBackTheBuiltTextIsNoEdit() = assertNull(Draft().type("x", "built").type("built", "built").edit)

    @Test fun removingAQuotedLineIsAnEdit() {
        val d = Draft().removeLine("Supplied by X", "Name\n\nSupplied by X\n\nEnd")
        assertEquals("Name\n\nEnd", d.edit)
        assertTrue(d.unsent)
    }

    @Test fun rememberedTicksKeepOffOffAndIgnoreUnknownOnes() {
        val ticks = listOf(Tick("a", "A", true), Tick("b", "B", false), Tick("c", "C", true), Tick("d", "D", true, "no"))
        val saved = TickMemory.decode(TickMemory.encode(mapOf("a" to false, "b" to true, "gone" to true)))
        assertEquals(setOf("b", "c"), TickMemory.on(ticks, saved))
        assertEquals(setOf("a", "c"), TickMemory.on(ticks, TickMemory.decode(null)))
    }
}
