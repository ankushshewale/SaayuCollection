package com.saayu.collection.domain

import com.saayu.collection.data.SareeColor
import org.junit.Assert.assertEquals
import org.junit.Test

class SharePhotosTest {
    private fun color(name: String, photo: String) = SareeColor(sareeId = 1, colorName = name, colorHex = "", photoPath = photo)
    private val photos = listOf("a", "b", "c")
    private fun paths(colors: List<SareeColor>, vararg picked: String) = SharePhotos.choose(photos, colors, picked.toSet()).map { it.first }

    @Test fun onlyTickedColorsAndPlainPhotosWhenAllAreTicked() {
        val colors = listOf(color("Red", "a"), color("Blue", "b"))
        assertEquals(listOf("a"), paths(colors, "Red"))
        assertEquals(listOf("a", "b", "c"), paths(colors, "Red", "Blue"))
        assertEquals(emptyList<String>(), paths(colors))
    }

    @Test fun aTypedColorBringsEveryPhoto() {
        val colors = listOf(color("Red", "a"), color("Green", ""))
        assertEquals(listOf("a", "b", "c"), paths(colors, "Green"))
    }

    @Test fun aSareeWithNoColorsSendsEverything() = assertEquals(photos, paths(emptyList()))

    @Test fun aPhotoWithTwoColorsNamesOnlyTheTickedOne() {
        val colors = listOf(color("Red", "a"), color("Gold", "a"))
        assertEquals(listOf("Gold"), SharePhotos.choose(listOf("a"), colors, setOf("Gold")).single().second.map { it.colorName })
    }
}
