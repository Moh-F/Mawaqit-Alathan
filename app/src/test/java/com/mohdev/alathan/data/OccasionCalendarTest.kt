// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

class OccasionCalendarTest {
    private val zone = TimeZone.getTimeZone("Europe/Berlin")
    private val mosque = "https://mawaqit.net/en/example-mosque"
    private fun at(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long =
        GregorianCalendar(zone, Locale.US).apply {
            clear()
            set(y, m - 1, d, h, min)
        }.timeInMillis

    private fun row(date: String, fajr: String = "06:10", maghrib: String = "17:45", imsak: Int? = null, url: String = mosque) =
        DayTimes(date, listOf(Prayer("fajr", fajr, null), Prayer("maghrib", maghrib, null)),
            "mawaqit", "Mosque", null, 0L, url, imsakBeforeFajr = imsak)

    @Test fun civilCalendarMatchesTizenAndAdjustment() {
        assertEquals(HijriDate(1448, 9, 1), OccasionCalendar.date(at(2027, 2, 8), 0, zone))
        assertEquals(HijriDate(1448, 9, 2), OccasionCalendar.date(at(2027, 2, 8), 1, zone))
        assertEquals(HijriDate(1448, 10, 1), OccasionCalendar.date(at(2027, 3, 10), 0, zone))
        val ramadan = OccasionCalendar.events.first { it.key == "ramadan" }
        assertEquals(1, OccasionCalendar.daysUntil(ramadan, at(2027, 2, 7, 23, 59), 0, zone))
        assertEquals(0, OccasionCalendar.daysUntil(ramadan, at(2027, 2, 8, 23, 59), 0, zone))
        assertTrue(OccasionCalendar.daysUntil(ramadan, at(2027, 2, 9), 0, zone) > 300)
    }

    @Test fun calendarDaysDoNotUseElapsedHoursAcrossDst() {
        val target = OccasionCalendar.date(at(2027, 3, 29), 0, zone)
        val event = Occasion("test", target.month, target.day)
        assertEquals(2, OccasionCalendar.daysUntil(event, at(2027, 3, 27, 23, 59), 0, zone))
        assertEquals(1, OccasionCalendar.daysUntil(event, at(2027, 3, 28, 23, 59), 0, zone))
        val white = OccasionCalendar.events.first { it.key == "whiteDays" }
        assertEquals(0, OccasionCalendar.daysUntil(white, at(2027, 2, 21), 0, zone))
    }

    @Test fun rejectsWrongMosqueAndWrongDateAndNeverReusesTodayForTomorrow() {
        val now = at(2026, 12, 20, 20)
        val today = row("2026-12-20")
        val tomorrow = row("2026-12-21", fajr = "06:11")
        assertNull(DatedPrayerRows.match(row("2026-12-19"), mosque, now, zone = zone))
        assertNull(DatedPrayerRows.match(row("2026-12-20", url = "https://mawaqit.net/other"), mosque, now, zone = zone))
        assertNull(DatedPrayerRows.next(today, null, "fajr", mosque, now, zone))
        assertNull(DatedPrayerRows.next(null, tomorrow, "fajr", mosque, now, zone))
        assertNull(DatedPrayerRows.next(today, today, "fajr", mosque, now, zone))
        assertEquals(at(2026, 12, 21, 6, 11), DatedPrayerRows.next(today, tomorrow, "fajr", mosque, now, zone))
    }

    @Test fun ramadanStartsAfterMosqueMaghribAndImsakNeedsMosqueOffset() {
        val eve = row("2027-02-07")
        assertFalse(DatedPrayerRows.ramadanAt(eve, mosque, at(2027, 2, 7, 17, 44), 0, zone))
        assertTrue(DatedPrayerRows.ramadanAt(eve, mosque, at(2027, 2, 7, 17, 45), 0, zone))
        val today = row("2027-02-08")
        val tomorrow = row("2027-02-09", fajr = "06:09", imsak = 5)
        val early = at(2027, 2, 8, 5)
        assertEquals(FastingTarget("fajr", at(2027, 2, 8, 6, 10)), DatedPrayerRows.fastingTarget(today, null, mosque, early, zone))
        assertEquals(FastingTarget("imsak", at(2027, 2, 8, 6, 3)),
            DatedPrayerRows.fastingTarget(today.copy(imsakBeforeFajr = 7), null, mosque, early, zone))
        assertEquals(FastingTarget("iftar", at(2027, 2, 8, 17, 45)), DatedPrayerRows.fastingTarget(today, null, mosque, at(2027, 2, 8, 12), zone))
        assertNull(DatedPrayerRows.fastingTarget(today, null, mosque, at(2027, 2, 8, 19), zone))
        assertEquals(FastingTarget("imsak", at(2027, 2, 9, 6, 4)), DatedPrayerRows.fastingTarget(today, tomorrow, mosque, at(2027, 2, 8, 19), zone))
    }

    @Test fun optionalMosqueMetadataPreservesExactTimesAndCacheCompatibility() {
        val calendar = JSONArray()
        repeat(12) { month ->
            calendar.put(if (month == 11) JSONObject().put("20", JSONArray(listOf("06:10", "12:30", "14:20", "17:45", "19:00"))) else JSONObject())
        }
        val conf = JSONObject().put("calendar", calendar).put("hijriAdjustment", "-1").put("imsakNbMinBeforeFajr", "8")
        val date = GregorianCalendar(zone).apply { timeInMillis = at(2026, 12, 20) }
        val result = PrayerParser.fromMawaqit("var confData = $conf;", date, "2026-12-20", 0L, mosque)!!
        assertEquals(listOf("06:10", "12:30", "14:20", "17:45", "19:00"), result.prayers.map { it.time })
        assertEquals(-1, result.hijriAdjustment)
        assertEquals(8, result.imsakBeforeFajr)
        assertEquals(result, DayTimes.fromJson(result.toJson()))
        val old = result.toJson().apply { remove("hijriAdjustment"); remove("imsakBeforeFajr") }
        val oldRow = DayTimes.fromJson(old)
        assertNull(oldRow.hijriAdjustment)
        assertNull(oldRow.imsakBeforeFajr)
        assertEquals(result.prayers, oldRow.prayers)
    }
}
