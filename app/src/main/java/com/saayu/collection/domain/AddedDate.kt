package com.saayu.collection.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** When a saree was first added, as shown on its card and detail. Editing never changes it. */
object AddedDate {
    private val format = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

    /** [createdAt] is the saved time in milliseconds; a missing one (0 or less) is not turned into a date. */
    fun label(createdAt: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        "Added on " + if (createdAt > 0) format.format(Instant.ofEpochMilli(createdAt).atZone(zone)) else "Not available"
}
