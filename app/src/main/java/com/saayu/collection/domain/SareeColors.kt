package com.saayu.collection.domain

import kotlin.math.pow
import kotlin.math.sqrt

data class NamedColor(val name: String, val hex: Int)

/** About 30 saree color names, and a way to map any photo color to the nearest name. */
object SareeColors {
    val all: List<NamedColor> = listOf(
        NamedColor("Red", 0xC62828),
        NamedColor("Maroon", 0x6D1A2E),
        NamedColor("Wine", 0x722F37),
        NamedColor("Pink", 0xF4A6C0),
        NamedColor("Baby Pink", 0xF8D7E3),
        NamedColor("Rani Pink", 0xD81B7A),
        NamedColor("Magenta", 0xB0147E),
        NamedColor("Peach", 0xF7B896),
        NamedColor("Orange", 0xEF7B1A),
        NamedColor("Rust", 0xA84A28),
        NamedColor("Mustard", 0xE0A526),
        NamedColor("Yellow", 0xF2D41F),
        NamedColor("Gold", 0xC9A227),
        NamedColor("Lime Green", 0xA6C93A),
        NamedColor("Green", 0x2E8B3E),
        NamedColor("Bottle Green", 0x1B4D2E),
        NamedColor("Olive", 0x7A7A2B),
        NamedColor("Peacock Green", 0x1E9C8B),
        NamedColor("Teal", 0x0F6B73),
        NamedColor("Turquoise", 0x3CC8C8),
        NamedColor("Sky Blue", 0x7EC3E8),
        NamedColor("Blue", 0x2F6FD0),
        NamedColor("Royal Blue", 0x2A3E9E),
        NamedColor("Navy Blue", 0x14214D),
        NamedColor("Purple", 0x6A2C91),
        NamedColor("Lavender", 0xBBA4DE),
        NamedColor("Brown", 0x6B4226),
        NamedColor("Beige", 0xD8C3A5),
        NamedColor("Cream", 0xF5EBD6),
        NamedColor("White", 0xFAFAFA),
        NamedColor("Grey", 0x8E8E93),
        NamedColor("Black", 0x1A1A1A),
    )

    fun byName(name: String): NamedColor? = all.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }

    /** The saree color name closest to an RGB value (0xRRGGBB), compared in CIE Lab. */
    fun nearest(rgb: Int): NamedColor {
        val target = lab(rgb)
        return all.minBy { distance(target, lab(it.hex)) }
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
