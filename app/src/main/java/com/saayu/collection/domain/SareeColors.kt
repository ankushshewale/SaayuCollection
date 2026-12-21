package com.saayu.collection.domain

import kotlin.math.pow
import kotlin.math.sqrt

data class NamedColor(val name: String, val hex: Int)

/**
 * Saree color names. [detectable] are the names a photo can be matched to; their values were measured on
 * real photos of plain saree bodies, so they are darker than a paint chart (shadows, folds). [all] adds
 * older names that stay valid for typing and for sarees already saved.
 */
object SareeColors {
    val detectable: List<NamedColor> = listOf(
        NamedColor("Red", 0xA30000),
        NamedColor("Crimson Red", 0x880010),
        NamedColor("Maroon", 0x640A1C),
        NamedColor("Wine Purple", 0x4A1236),
        NamedColor("Magenta Purple", 0x7E0149),
        NamedColor("Rani Pink", 0x8C002B),
        NamedColor("Magenta Pink", 0xAF3470),
        NamedColor("Dusty Mauve", 0xA8647C),
        NamedColor("Lavender Blue", 0x504B75),
        NamedColor("Lavender", 0x775A80),
        NamedColor("Violet", 0x170C4A),
        NamedColor("Royal Blue", 0x011458),
        NamedColor("Navy Blue", 0x121527),
        NamedColor("Black", 0x141413),
        NamedColor("Coffee Brown", 0x25191A),
        NamedColor("Olive Green", 0x4C4C01),
        NamedColor("Rust Orange", 0xB33502),
        NamedColor("Mustard Brown", 0x894800),
        NamedColor("Golden Mustard", 0xAA6603),
        NamedColor("Mustard Gold", 0x9F7800),
        NamedColor("Lime Green", 0x9C8601),
        NamedColor("Antique Gold", 0x8B7245),
        NamedColor("Golden Beige", 0xC29A63),
        NamedColor("Marigold Orange", 0xE07200),
        NamedColor("Yellow", 0xF5B000),
        NamedColor("Pastel Yellow", 0xDCCB7B),
        NamedColor("Emerald Green", 0x054B15),
        NamedColor("Bottle Green", 0x112B10),
        NamedColor("Dark Teal", 0x004A42),
        NamedColor("Turquoise", 0x03756F),
        NamedColor("Parrot Green", 0x337202),
        NamedColor("Sage Green", 0x407557),
        NamedColor("Sky Blue", 0x00859C),
        NamedColor("Slate Grey", 0x3C4D51),
        NamedColor("Off White", 0xDAD6CC),
        NamedColor("Pink", 0xF4A6C0),
        NamedColor("Baby Pink", 0xF8D7E3),
        NamedColor("Peach", 0xF7B896),
        NamedColor("Beige", 0xD8C3A5),
        NamedColor("Cream", 0xF5EBD6),
        NamedColor("White", 0xFAFAFA),
        NamedColor("Grey", 0x8E8E93),
        NamedColor("Brown", 0x6B4226),
        NamedColor("Blue", 0x2F6FD0),
        NamedColor("Purple", 0x6A2C91),
        NamedColor("Green", 0x2E8B3E),
    )

    private val legacy: List<NamedColor> = listOf(
        NamedColor("Wine", 0x722F37),
        NamedColor("Magenta", 0xB0147E),
        NamedColor("Orange", 0xEF7B1A),
        NamedColor("Rust", 0xA84A28),
        NamedColor("Mustard", 0xE0A526),
        NamedColor("Gold", 0xC9A227),
        NamedColor("Olive", 0x7A7A2B),
        NamedColor("Peacock Green", 0x1E9C8B),
        NamedColor("Teal", 0x0F6B73),
    )

    val all: List<NamedColor> = detectable + legacy

    fun byName(name: String): NamedColor? = all.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }

    /** The saree color name closest to an RGB value (0xRRGGBB), compared in CIE Lab. */
    fun nearest(rgb: Int): NamedColor {
        val target = lab(rgb)
        return detectable.minBy { distance(target, lab(it.hex)) }
    }

    /**
     * The one color of a saree body in a photo (pixels 0xAARRGGBB, row by row). The saree lies folded with
     * the pallu on top, so only the lower middle (the body) is read: 20% to 80% across, 60% to 90% down.
     * The median of each channel ignores the gold border, the buttis and stray background.
     */
    fun bodyColor(pixels: IntArray, width: Int, height: Int): NamedColor {
        val x0 = (width * 0.2).toInt(); val x1 = (width * 0.8).toInt()
        val y0 = (height * 0.6).toInt(); val y1 = (height * 0.9).toInt()
        val n = (x1 - x0).coerceAtLeast(0) * (y1 - y0).coerceAtLeast(0)
        if (n == 0) return nearest(pixels.firstOrNull() ?: 0)
        val r = IntArray(n); val g = IntArray(n); val b = IntArray(n)
        var i = 0
        for (y in y0 until y1) for (x in x0 until x1) {
            val p = pixels[y * width + x]
            r[i] = (p shr 16) and 255; g[i] = (p shr 8) and 255; b[i] = p and 255; i++
        }
        r.sort(); g.sort(); b.sort()
        return nearest((r[n / 2] shl 16) or (g[n / 2] shl 8) or b[n / 2])
    }

    private fun distance(a: DoubleArray, b: DoubleArray): Double =
        sqrt((a[0] - b[0]).pow(2) + (a[1] - b[1]).pow(2) + (a[2] - b[2]).pow(2))

    private fun lab(rgb: Int): DoubleArray {
        fun lin(c: Int): Double {
            val v = c / 255.0
            return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        val r = lin((rgb shr 16) and 0xFF)
        val g = lin((rgb shr 8) and 0xFF)
        val b = lin(rgb and 0xFF)
        val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
        val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
        val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
        fun f(t: Double) = if (t > 0.008856) Math.cbrt(t) else 7.787 * t + 16.0 / 116
        val fx = f(x); val fy = f(y); val fz = f(z)
        return doubleArrayOf(116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz))
    }

    fun hexString(rgb: Int) = "#%06X".format(rgb and 0xFFFFFF)
    fun parseHex(hex: String): Int? = hex.removePrefix("#").toIntOrNull(16)
}
