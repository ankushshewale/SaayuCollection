package com.saayu.collection

import com.saayu.collection.domain.OrderDays
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class OrderDaysTest {
    private val zone = TimeZone.getTimeZone("Asia/Kolkata")
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int): Long =
        Calendar.getInstance(zone).apply { clear(); set(y, m, d, h, min) }.timeInMillis

    private val now = at(2026, Calendar.DECEMBER, 21, 15, 0)

    @Test fun labelsTodayAndYesterday() {
        assertEquals("Today", OrderDays.label(at(2026, Calendar.DECEMBER, 21, 0, 5), now, zone))
        assertEquals("Yesterday", OrderDays.label(at(2026, Calendar.DECEMBER, 20, 23, 59), now, zone))
        assertEquals("Mon, 21 Dec 2026", OrderDays.sub(now, now, zone))
    }

    @Test fun olderDaysShowTheDate() {
        assertEquals("Sat, 19 Dec 2026", OrderDays.label(at(2026, Calendar.DECEMBER, 19, 13, 5), now, zone))
        assertEquals("", OrderDays.sub(at(2026, Calendar.DECEMBER, 19, 13, 5), now, zone))
    }

    @Test fun sameDayStartsTogether() {
        assertEquals(
            OrderDays.startOfDay(at(2026, Calendar.DECEMBER, 21, 9, 30), zone),
            OrderDays.startOfDay(at(2026, Calendar.DECEMBER, 21, 23, 0), zone),
        )
    }

    @Test fun profitAndCounts() {
        assertEquals(120, OrderDays.profit(600, 480))
        assertEquals("1 order", OrderDays.orders(1))
        assertEquals("3 orders", OrderDays.orders(3))
    }
}
