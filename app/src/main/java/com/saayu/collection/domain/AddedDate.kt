package com.saayu.collection.domain

import java.time.ZoneId

/** When a saree was first added, as shown on its card and detail. Editing never changes it. */
object AddedDate {
    /** [createdAt] is the saved time in milliseconds; a missing one (0 or less) is not turned into a date. */
    fun label(createdAt: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        "Added on " + if (createdAt > 0) DisplayDate.day(createdAt, zone) else "Not available"
}
