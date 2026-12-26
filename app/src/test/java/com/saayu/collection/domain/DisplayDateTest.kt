package com.saayu.collection.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class DisplayDateTest {
    private val utc = ZoneId.of("UTC")

    @Test fun writesDayShortMonthAndYear() {
        assertEquals("5 Sep 2026", DisplayDate.day(LocalDate.of(2026, 9, 5)))
        assertEquals("22 Dec 2026", DisplayDate.day(Instant.parse("2026-12-22T10:00:00Z").toEpochMilli(), utc))
    }

    @Test fun keepsTheTimeBesideTheDate() {
        assertEquals("22 Dec 2026, 3:45 PM", DisplayDate.dayTime(Instant.parse("2026-12-22T15:45:00Z").toEpochMilli(), utc))
    }
}
