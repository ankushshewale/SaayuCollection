package com.saayu.collection.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class DateGroupsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 12, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test fun newestDayFirstAndNewestFirstInsideIt() {
        val times = listOf<Long?>(at(23, 9), at(24, 1), at(23, 23), at(24, 20))
        val groups = DateGroups.byDay(times, { it }, zone)
        assertEquals(listOf(LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 23)), groups.map { it.first })
        assertEquals(listOf(at(24, 20), at(24, 1)), groups[0].second)
        assertEquals(listOf(at(23, 23), at(23, 9)), groups[1].second)
    }

    @Test fun noDateGoesLastAndIsNotInvented() {
        val groups = DateGroups.byDay(listOf("gone", "kept"), { if (it == "gone") null else at(20, 8) }, zone)
        assertEquals(listOf(LocalDate.of(2026, 12, 20), null), groups.map { it.first })
        assertEquals(listOf("gone"), groups[1].second)
        assertEquals(1, DateGroups.byDay(listOf(0L), { it }, zone).size)
        assertEquals(null, DateGroups.byDay(listOf(0L), { it }, zone)[0].first)
    }
}
