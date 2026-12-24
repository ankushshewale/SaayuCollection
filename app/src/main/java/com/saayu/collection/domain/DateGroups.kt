package com.saayu.collection.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Lists under one heading per calendar day. The laptop does the same in its own time zone (`byDay` in app.js). */
object DateGroups {
    /** Newest day first and newest first inside a day. Things with no date keep their order, in a last group. */
    fun <T> byDay(items: List<T>, at: (T) -> Long?, zone: ZoneId = ZoneId.systemDefault()): List<Pair<LocalDate?, List<T>>> {
        val (dated, undated) = items.partition { (at(it) ?: 0L) > 0L }
        val days = dated.sortedByDescending { at(it) }
            .groupBy<T, LocalDate?> { Instant.ofEpochMilli(at(it)!!).atZone(zone).toLocalDate() }
            .toList()
        return if (undated.isEmpty()) days else days + (null to undated)
    }
}
