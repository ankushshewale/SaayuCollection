package com.saayu.collection.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * How a date is written wherever a person reads it: "22 Dec 2026" ("Sep", never "Sept"). Display only; stored
 * values, sorting and filtering do not use it. The laptop does the same in `dateText` (app.js).
 */
object DisplayDate {
    private val day = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val dayAndTime = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH)

    fun day(date: LocalDate): String = day.format(date)

    fun day(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String = day.format(Instant.ofEpochMilli(millis).atZone(zone))

    fun dayTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String = dayAndTime.format(Instant.ofEpochMilli(millis).atZone(zone))
}
