// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

internal data class HijriDate(val year: Int, val month: Int, val day: Int)
internal data class Occasion(val key: String, val month: Int, val day: Int, val duration: Int = 1, val monthly: Boolean = false)

/** The same arithmetic (civil/tabular) Hijri calendar used by the Tizen board.
 * Calendar dates are estimates, not an announcement of moon sighting.
 * A local civil day is used rather than elapsed 24-hour intervals across DST.
 */
internal object OccasionCalendar {
    private const val DAY_MS = 86_400_000L
    private const val EPOCH_JDN = 1_948_440L
    private const val UNIX_JDN = 2_440_588L

    val events = listOf(
        Occasion("ramadan", 9, 1),
        Occasion("fitr", 10, 1),
        Occasion("adha", 12, 10),
        Occasion("dhul10", 12, 1, 10),
        Occasion("arafah", 12, 9),
        Occasion("hijriNewYear", 1, 1),
        Occasion("ashura", 1, 10),
        Occasion("last10", 9, 21, 10),
        Occasion("whiteDays", 1, 13, 3, monthly = true),
    )

    private fun jdn(year: Int, month: Int, day: Int): Long =
        EPOCH_JDN - 1 + day + (59L * (month - 1) + 1) / 2 +
            (year - 1) * 354L + (3L + 11L * year) / 30

    private fun localJdn(now: Long, zone: TimeZone): Long {
        val local = GregorianCalendar(zone, Locale.US).apply { timeInMillis = now }
        val utc = GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }
        return Math.floorDiv(utc.timeInMillis, DAY_MS) + UNIX_JDN
    }

    private fun hijri(julian: Long): HijriDate {
        val year = ((30 * (julian - EPOCH_JDN) + 10_646) / 10_631).toInt()
        var month = 1
        while (month < 12 && julian >= jdn(year, month + 1, 1)) month++
        return HijriDate(year, month, (julian - jdn(year, month, 1) + 1).toInt())
    }

    fun date(now: Long, adjustment: Int = 0, zone: TimeZone = TimeZone.getDefault()): HijriDate =
        hijri(localJdn(now, zone) + adjustment.coerceIn(-2, 2))

    /**
     * MAWAQIT's Kuwaiti arithmetic calendar for the displayed mosque date, in contrast
     * to the civil estimate used for prospective occasions. See MAWAQIT's official
     * mawaqit-py Hijri documentation. Never changes the prayer calendar.
     */
    fun mosqueDate(now: Long, adjustment: Int, force30: Boolean, zone: TimeZone = TimeZone.getDefault()): HijriDate {
        val elapsed = localJdn(now, zone) + adjustment.coerceIn(-2, 2) - 1_948_084L
        val cycle = Math.floorDiv(elapsed, 10_631L)
        val withinCycle = Math.floorMod(elapsed, 10_631L)
        val yearDays = 10_631.0 / 30.0
        val yearInCycle = kotlin.math.floor((withinCycle - 8.01 / 60.0) / yearDays).toLong()
        val dayOfYear = withinCycle - kotlin.math.floor(yearInCycle * yearDays + 8.01 / 60.0).toLong()
        val month = kotlin.math.floor((dayOfYear + 28.5001) / 29.5).toInt().coerceIn(1, 12)
        val day = (dayOfYear - kotlin.math.floor(29.5001 * month - 29).toLong()).toInt()
        val year = (cycle * 30 + yearInCycle).toInt()
        if (!force30) return HijriDate(year, month, day)
        return if (day != 1) HijriDate(year, month, 30)
        else if (month == 1) HijriDate(year - 1, 12, 30)
        else HijriDate(year, month - 1, 30)
    }

    /** On an occasion itself return 0, rather than immediately jumping to next year. */
    fun daysUntil(event: Occasion, now: Long, adjustment: Int = 0, zone: TimeZone = TimeZone.getDefault()): Int {
        val today = localJdn(now, zone) + adjustment.coerceIn(-2, 2)
        val current = hijri(today)
        fun remaining(year: Int, month: Int): Int? {
            val start = jdn(year, month, event.day)
            val end = minOf(start + event.duration, jdn(if (month == 12) year + 1 else year,
                if (month == 12) 1 else month + 1, 1))
            return when {
                today in start until end -> 0
                start > today -> (start - today).toInt()
                else -> null
            }
        }
        if (event.monthly) {
            remaining(current.year, current.month)?.let { return it }
            val nextMonth = if (current.month == 12) 1 else current.month + 1
            return requireNotNull(remaining(current.year + if (current.month == 12) 1 else 0, nextMonth))
        }
        return remaining(current.year, event.month) ?: requireNotNull(remaining(current.year + 1, event.month))
    }
}

/** Only an actual dated row for the configured mosque can drive prayer-related counters. */
internal data class FastingTarget(val key: String, val at: Long)

internal object DatedPrayerRows {
    fun dateKey(now: Long, dayOffset: Int = 0, zone: TimeZone = TimeZone.getDefault()): String {
        val c = GregorianCalendar(zone, Locale.US).apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, dayOffset)
        }
        return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    fun match(row: DayTimes?, mosqueUrl: String, now: Long, dayOffset: Int = 0, zone: TimeZone = TimeZone.getDefault()): DayTimes? =
        row?.takeIf { mosqueUrl.isNotBlank() && it.source == "mawaqit" && it.mosqueUrl == mosqueUrl &&
            it.date == dateKey(now, dayOffset, zone) }

    fun prayerAt(row: DayTimes?, id: String, now: Long, dayOffset: Int, zone: TimeZone = TimeZone.getDefault()): Long? {
        if (row == null || row.source != "mawaqit" || row.date != dateKey(now, dayOffset, zone)) return null
        val time = row.prayers.firstOrNull { it.id == id }?.time ?: return null
        val m = Regex("([0-9]{2}):([0-9]{2})").matchEntire(time) ?: return null
        val hour = m.groupValues[1].toInt()
        val minute = m.groupValues[2].toInt()
        if (hour !in 0..23 || minute !in 0..59) return null
        return runCatching {
            GregorianCalendar(zone, Locale.US).apply {
                timeInMillis = now
                add(Calendar.DAY_OF_YEAR, dayOffset)
                isLenient = false
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }.getOrNull()
    }

    fun next(today: DayTimes?, tomorrow: DayTimes?, id: String, mosqueUrl: String, now: Long, zone: TimeZone = TimeZone.getDefault()): Long? {
        val validToday = match(today, mosqueUrl, now, 0, zone) ?: return null
        val validTomorrow = match(tomorrow, mosqueUrl, now, 1, zone)
        val todayAt = prayerAt(validToday, id, now, 0, zone) ?: return null
        return if (todayAt > now) todayAt else prayerAt(validTomorrow, id, now, 1, zone)?.takeIf { it > now }
    }

    /** Imsak is derived solely from an explicitly provided mosque offset.
     * With no offset, show Fajr, never invent a separate imsak time.
     */
    fun fastingTarget(today: DayTimes?, tomorrow: DayTimes?, mosqueUrl: String, now: Long, zone: TimeZone = TimeZone.getDefault()): FastingTarget? {
        val row = match(today, mosqueUrl, now, 0, zone) ?: return null
        val fajr = prayerAt(row, "fajr", now, 0, zone) ?: return null
        val maghrib = prayerAt(row, "maghrib", now, 0, zone) ?: return null
        val start = row.imsakBeforeFajr?.let { fajr - it * 60_000L } ?: fajr
        if (now < start) return FastingTarget(if (row.imsakBeforeFajr != null) "imsak" else "fajr", start)
        if (now < maghrib) return FastingTarget("iftar", maghrib)
        val nextRow = match(tomorrow, mosqueUrl, now, 1, zone) ?: return null
        val nextFajr = prayerAt(nextRow, "fajr", now, 1, zone) ?: return null
        val nextStart = nextRow.imsakBeforeFajr?.let { nextFajr - it * 60_000L } ?: nextFajr
        return FastingTarget(if (nextRow.imsakBeforeFajr != null) "imsak" else "fajr", nextStart).takeIf { it.at > now }
    }

    /** At Maghrib, the next estimated Hijri day begins; no guessed Maghrib when unavailable. */
    fun ramadanAt(today: DayTimes?, mosqueUrl: String, now: Long, adjustment: Int, zone: TimeZone = TimeZone.getDefault()): Boolean {
        val row = match(today, mosqueUrl, now, 0, zone) ?: return false
        val maghrib = prayerAt(row, "maghrib", now, 0, zone) ?: return false
        val date = if (now >= maghrib) GregorianCalendar(zone, Locale.US).apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis else now
        return OccasionCalendar.date(date, adjustment, zone).month == 9
    }
}
