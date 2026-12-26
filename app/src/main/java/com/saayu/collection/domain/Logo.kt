package com.saayu.collection.domain

import org.json.JSONArray
import org.json.JSONObject

/** The optional logo on shared copies of pictures. Originals are never touched. */
enum class LogoForm(val key: String, val label: String) { FULL("full", "Full logo"), PEACOCK("peacock", "Peacock") }

enum class LogoBackground(val key: String, val label: String) { CLEAR("clear", "Transparent"), WHITE("white", "White"), BURGUNDY("burgundy", "Deep Burgundy") }

/**
 * Where the logo sits. [x] and [y] run from 0 (left, top) to 1 (right, bottom) of the room left inside the
 * margin, so the logo can never be cut off. [size] is its width as a share of the picture's width.
 */
data class LogoPlace(val x: Float = 1f, val y: Float = 1f, val size: Float = DEFAULT_SIZE) {
    fun tidy() = LogoPlace(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f), size.coerceIn(MIN_SIZE, MAX_SIZE))

    companion object {
        const val MIN_SIZE = 0.12f
        const val MAX_SIZE = 0.45f
        const val DEFAULT_SIZE = 0.26f
        /** Under this the wording of the full logo is hard to read. */
        const val SMALL = 0.24f
    }
}

/** A rectangle in the picture's own pixels. */
data class LogoRect(val left: Float, val top: Float, val width: Float, val height: Float)

/**
 * The logo of one share. Off unless switched on. With [selected] null every picture gets it, otherwise only
 * those named. [own] holds the pictures placed or sized differently. Pictures are named by a key that stays
 * the same while the share is open, such as the photo's path.
 */
data class LogoChoice(
    val on: Boolean = false,
    val form: LogoForm = LogoForm.FULL,
    val background: LogoBackground = LogoBackground.WHITE,
    val place: LogoPlace = LogoPlace(),
    val selected: Set<String>? = null,
    val own: Map<String, LogoPlace> = emptyMap(),
    /** Parcel labels only: in a strip under the photo, so nothing on the label is covered. */
    val below: Boolean = true,
    /** The ticks to come back to after "All photos". */
    val kept: Set<String>? = null,
) {
    fun everyPhoto() = copy(selected = null, kept = selected ?: kept)

    /** Back to choosing photos: the ticks as they were, or at first every picture of [keys] ticked. */
    fun onlySelected(keys: Collection<String>) = copy(selected = selected ?: kept ?: keys.toSet())

    fun has(key: String) = on && (selected == null || key in selected)
    fun placeFor(key: String) = own[key] ?: place

    /** The only approved artwork for Deep Burgundy is the gold peacock: the full logo has no gold version in use. */
    val shownForm: LogoForm get() = if (background == LogoBackground.BURGUNDY) LogoForm.PEACOCK else form

    fun toJson(): String = JSONObject()
        .put("on", on).put("below", below).put("form", form.key).put("bg", background.key)
        .put("x", place.x.toDouble()).put("y", place.y.toDouble()).put("size", place.size.toDouble())
        .put("sel", selected?.let { JSONArray(it.toList()) } ?: JSONObject.NULL)
        .put("kept", kept?.let { JSONArray(it.toList()) } ?: JSONObject.NULL)
        .put("own", JSONObject().also { o -> own.forEach { (k, p) -> o.put(k, JSONObject().put("x", p.x.toDouble()).put("y", p.y.toDouble()).put("size", p.size.toDouble())) } })
        .toString()

    companion object {
        /** Anything missing or unreadable falls back to the default, and an unreadable whole means no logo. */
        fun fromJson(json: String?): LogoChoice {
            if (json.isNullOrBlank()) return LogoChoice()
            return runCatching {
                val o = JSONObject(json)
                fun place(p: JSONObject) = LogoPlace(p.optDouble("x", 1.0).toFloat(), p.optDouble("y", 1.0).toFloat(), p.optDouble("size", LogoPlace.DEFAULT_SIZE.toDouble()).toFloat()).tidy()
                val own = o.optJSONObject("own")
                LogoChoice(
                    on = o.optBoolean("on"),
                    below = o.optBoolean("below", true),
                    form = LogoForm.entries.firstOrNull { it.key == o.optString("form") } ?: LogoForm.FULL,
                    background = LogoBackground.entries.firstOrNull { it.key == o.optString("bg") } ?: LogoBackground.WHITE,
                    place = place(o),
                    selected = o.optJSONArray("sel")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() },
                    kept = o.optJSONArray("kept")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() },
                    own = own?.keys()?.asSequence()?.associateWith { place(own.getJSONObject(it)) }.orEmpty(),
                )
            }.getOrDefault(LogoChoice())
        }
    }
}

object LogoLayout {
    /** Room kept at the picture's edges, as a share of its width. */
    const val MARGIN = 0.03f
    /** Space around the artwork inside a plate, and the plate's corner, as shares of the logo's width. */
    const val PAD = 0.05f
    const val CORNER = 0.08f

    /** Height of the logo for a width of 1, plate included, from the artwork's own width and height. */
    fun heightPerWidth(artWidth: Int, artHeight: Int, plate: Boolean): Float {
        val art = if (plate) 1f - 2 * PAD else 1f
        return art * artHeight / artWidth + if (plate) 2 * PAD else 0f
    }

    /** The top left corner of a group card's tile holds its number: this share of the photo's width. */
    const val TILE_NUMBER = 0.21f

    /** [keepClear] is a square in the top left, as a share of the width, that the logo moves down out of. */
    fun rect(pictureWidth: Float, pictureHeight: Float, heightPerWidth: Float, place: LogoPlace, keepClear: Float = 0f): LogoRect {
        val margin = MARGIN * pictureWidth
        val roomW = pictureWidth - 2 * margin
        val roomH = (pictureHeight - 2 * margin).coerceAtLeast(1f)
        var w = (place.size * pictureWidth).coerceAtMost(roomW)
        // A very wide, short picture: shrink rather than cut.
        if (w * heightPerWidth > roomH) w = roomH / heightPerWidth
        val h = w * heightPerWidth
        val left = margin + place.x * (roomW - w)
        var top = margin + place.y * (roomH - h)
        val clear = keepClear * pictureWidth
        if (left < clear && top < clear) top = clear.coerceAtMost(margin + roomH - h)
        return LogoRect(left, top, w, h)
    }
}
