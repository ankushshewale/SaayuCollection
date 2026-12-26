package com.saayu.collection.domain

/** When to remind about a backup. A reminder never makes or sends one. */
object BackupReminder {
    const val DEFAULT_DAYS = 7
    /** 0 is Off. */
    val CHOICES = listOf(7, 14, 30, 0)
    private const val DAY = 24L * 60 * 60 * 1000

    fun label(days: Int): String = if (days == 0) "Off" else "Every $days days"

    /** True when [hasData] has not been backed up for [days] days. [last] is 0 if it never was. */
    fun due(now: Long, last: Long, days: Int, hasData: Boolean, snoozedUntil: Long = 0): Boolean =
        days > 0 && hasData && now >= snoozedUntil && (last == 0L || now - last >= days * DAY)

    /** Whether to send a notification again: once per interval at most, and afresh after each backup. */
    fun notify(now: Long, last: Long, days: Int, hasData: Boolean, notifiedAt: Long, snoozedUntil: Long = 0): Boolean =
        due(now, last, days, hasData, snoozedUntil) && (notifiedAt == 0L || notifiedAt < last || now - notifiedAt >= days * DAY)

    fun daysSince(now: Long, last: Long): Int = ((now - last) / DAY).toInt()

    fun snooze(now: Long): Long = now + DAY
}
