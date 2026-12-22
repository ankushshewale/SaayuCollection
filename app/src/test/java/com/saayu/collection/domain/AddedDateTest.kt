package com.saayu.collection.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class AddedDateTest {
    private val time = Instant.parse("2026-12-22T20:00:00Z").toEpochMilli()

    @Test fun showsTheDayInTheGivenTimeZone() {
        assertEquals("Added on 22 December 2026", AddedDate.label(time, ZoneId.of("UTC")))
        assertEquals("Added on 23 December 2026", AddedDate.label(time, ZoneId.of("Asia/Kolkata")))
    }

    @Test fun writesEveryMonthInFull() {
        val months = (1..12).map { AddedDate.label(Instant.parse("2026-%02d-05T12:00:00Z".format(it)).toEpochMilli(), ZoneId.of("UTC")) }
        val names = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
        assertEquals(names.map { "Added on 5 $it 2026" }, months)
    }

    @Test fun aMissingTimeIsNotTurnedIntoADate() {
        assertEquals("Added on Not available", AddedDate.label(0))
        assertEquals("Added on Not available", AddedDate.label(-1))
    }
}
