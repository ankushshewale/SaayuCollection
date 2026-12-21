package com.saayu.collection.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Groups the Orders list by the day the order was placed. */
object OrderDays {
    fun startOfDay(millis: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        val c = Calendar.getInstance(zone)
        c.timeInMillis = millis
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private fun daysBetween(dayStart: Long, todayStart: Long, zone: TimeZone): Int {
        val a = Calendar.getInstance(zone).apply { timeInMillis = dayStart }
        val b = Calendar.getInstance(zone).apply { timeInMillis = todayStart }
        val aDay = a.get(Calendar.YEAR) * 366 + a.get(Calendar.DAY_OF_YEAR)
        val bDay = b.get(Calendar.YEAR) * 366 + b.get(Calendar.DAY_OF_YEAR)
        return bDay - aDay
    }

    /** "Today", "Yesterday", or the weekday and date such as "Sat, 19 Dec". */
    fun label(millis: Long, now: Long, zone: TimeZone = TimeZone.getDefault()): String =
        when (daysBetween(startOfDay(millis, zone), startOfDay(now, zone), zone)) {
            0 -> "Today"
            1 -> "Yesterday"
            else -> fullDate(millis, zone)
        }

    /** The date to show beside "Today" and "Yesterday"; empty when the label already is the date. */
    fun sub(millis: Long, now: Long, zone: TimeZone = TimeZone.getDefault()): String =
        if (daysBetween(startOfDay(millis, zone), startOfDay(now, zone), zone) in 0..1) fullDate(millis, zone) else ""

    private fun fullDate(millis: Long, zone: TimeZone): String =
        SimpleDateFormat("EEE, d MMM yyyy", Locale.ENGLISH).apply { timeZone = zone }.format(Date(millis))

    /** Profit of an order: what the customer pays minus what the wholesaler charges. */
    fun profit(sellingPrice: Int, wholesalePrice: Int): Int = sellingPrice - wholesalePrice

    /** "1 order" or "3 orders". */
    fun orders(n: Int): String = if (n == 1) "1 order" else "$n orders"
}
