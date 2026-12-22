package com.saayu.collection.ui

import com.saayu.collection.data.SareeColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ColorTilesTest {
    private fun color(name: String, photo: String = "") = SareeColor(sareeId = 1, colorName = name, photoPath = photo)

    @Test
    fun oneTilePerNameWithItsFirstPhoto() {
        val tiles = colorTiles(listOf(color("Red", "a.jpg"), color("Blue", "b.jpg"), color("Red", "c.jpg")), "cover.jpg")
        assertEquals(listOf("Red", "Blue"), tiles.map { it.name })
        assertEquals(listOf("a.jpg", "b.jpg"), tiles.map { it.photo })
        assertEquals(listOf(2, 1), tiles.map { it.photoCount })
    }

    @Test
    fun coverStandsInOnlyForASingleColor() {
        assertEquals("cover.jpg", colorTiles(listOf(color("Red")), "cover.jpg").single().photo)
        assertNull(colorTiles(listOf(color("Red", "a.jpg"), color("Blue")), "cover.jpg").last().photo)
    }
}
