package com.saayu.collection.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class LogoTest {
    @Test fun offByDefaultAndSelectedOnlyGetsTheTickedOnes() {
        assertFalse(LogoChoice().has("a"))
        assertTrue(LogoChoice(on = true).has("a"))
        val some = LogoChoice(on = true, selected = setOf("a"))
        assertTrue(some.has("a"))
        assertFalse(some.has("b"))
        assertFalse(LogoChoice(on = true, selected = emptySet()).has("a"))
    }

    @Test fun ticksComeBackAfterAllPhotos() {
        val first = LogoChoice(on = true).onlySelected(listOf("a", "b"))
        assertEquals(setOf("a", "b"), first.selected)
        val some = first.copy(selected = setOf("b"))
        assertTrue(some.everyPhoto().has("a"))
        assertEquals(setOf("b"), some.everyPhoto().onlySelected(listOf("a", "b", "c")).selected)
    }

    @Test fun burgundyOnlyUsesThePeacock() {
        assertEquals(LogoForm.PEACOCK, LogoChoice(background = LogoBackground.BURGUNDY, form = LogoForm.FULL).shownForm)
        assertEquals(LogoForm.FULL, LogoChoice(background = LogoBackground.WHITE, form = LogoForm.FULL).shownForm)
    }

    @Test fun survivesSavingAndBadTextMeansNoLogo() {
        val c = LogoChoice(
            on = true, form = LogoForm.PEACOCK, background = LogoBackground.CLEAR, place = LogoPlace(0f, 0.5f, 0.2f),
            selected = setOf("a"), own = mapOf("a" to LogoPlace(1f, 0f, 0.4f)), below = false,
        )
        assertEquals(c, LogoChoice.fromJson(c.toJson()))
        assertEquals(LogoChoice(), LogoChoice.fromJson("not json"))
        assertEquals(LogoChoice(), LogoChoice.fromJson(null))
        assertEquals(LogoPlace.MAX_SIZE, LogoChoice.fromJson("""{"on":true,"size":9}""").place.size)
    }

    @Test fun theLogoAlwaysStaysInsideThePicture() {
        for ((w, h) in listOf(900f to 1200f, 1200f to 900f, 2000f to 200f)) {
            for (x in listOf(0f, 0.5f, 1f)) for (y in listOf(0f, 0.5f, 1f)) {
                val r = LogoLayout.rect(w, h, 1.2f, LogoPlace(x, y, LogoPlace.MAX_SIZE))
                assertTrue(r.left >= 0f && r.top >= 0f)
                assertTrue(r.left + r.width <= w + 0.01f && r.top + r.height <= h + 0.01f)
            }
        }
    }

    @Test fun thePlateAddsTheSameSpaceOnAllSides() {
        // Plate 1 wide: artwork 0.9 wide inside 0.05 of space, so its height is 0.9 x art shape plus 0.1.
        assertEquals(1.0f, LogoLayout.heightPerWidth(100, 100, plate = true), 0.0001f)
        assertEquals(0.55f, LogoLayout.heightPerWidth(100, 50, plate = true), 0.0001f)
        assertEquals(0.5f, LogoLayout.heightPerWidth(100, 50, plate = false), 0.0001f)
    }
}
