package com.saayu.collection.domain

import kotlin.math.max
import kotlin.math.min

/** A part of a label photo, as fractions of the upright picture. */
data class LabelRegion(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    /** A little wider on every side: a barcode needs its blank edges to be read. */
    fun withMargin(share: Float = 0.08f): LabelRegion {
        val x = (right - left) * share
        val y = (bottom - top) * share
        return LabelRegion(max(0f, left - x), max(0f, top - y), min(1f, right + x), min(1f, bottom + y))
    }

    companion object {
        /**
         * What a viewer shows of a photo fitted into a [boxW] by [boxH] box, then scaled by [scale] and turned
         * [turns] quarter turns about the middle, then moved by [dx], [dy]. Null when no photo is in view.
         */
        fun visible(boxW: Float, boxH: Float, imageW: Float, imageH: Float, scale: Float, turns: Int, dx: Float, dy: Float): LabelRegion? {
            if (boxW <= 0f || boxH <= 0f || imageW <= 0f || imageH <= 0f || scale <= 0f) return null
            val fit = min(boxW / imageW, boxH / imageH)
            val w = imageW * fit
            val h = imageH * fit
            // Each corner of the box, taken back to the photo as it lay before turning.
            val corners = listOf(0f to 0f, boxW to 0f, 0f to boxH, boxW to boxH).map { (x, y) ->
                val qx = (x - boxW / 2 - dx) / scale
                val qy = (y - boxH / 2 - dy) / scale
                val (px, py) = when (((turns % 4) + 4) % 4) {
                    1 -> qy to -qx
                    2 -> -qx to -qy
                    3 -> -qy to qx
                    else -> qx to qy
                }
                (px + w / 2) / w to (py + h / 2) / h
            }
            val left = corners.minOf { it.first }.coerceIn(0f, 1f)
            val right = corners.maxOf { it.first }.coerceIn(0f, 1f)
            val top = corners.minOf { it.second }.coerceIn(0f, 1f)
            val bottom = corners.maxOf { it.second }.coerceIn(0f, 1f)
            return if (right - left < 0.01f || bottom - top < 0.01f) null else LabelRegion(left, top, right, bottom)
        }
    }
}
