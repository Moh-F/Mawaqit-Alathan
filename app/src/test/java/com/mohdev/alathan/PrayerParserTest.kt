// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan

import com.mohdev.alathan.data.NextPrayer
import com.mohdev.alathan.data.Prayer
import com.mohdev.alathan.data.PrayerParser
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

class PrayerParserTest {
    private val mosqueUrl = "https://mawaqit.net/en/test-mosque"

    private fun html(): String {
        val months = JSONArray()
        repeat(12) { months.put(JSONObject()) }
        months.getJSONObject(0).put("26", JSONArray(listOf("05:30", "07:40", "12:45", "15:50", "18:20", "20:00")))
        months.getJSONObject(0).put("27", JSONArray(listOf("05:31", "07:39", "12:45", "15:51", "18:21", "20:01")))
        val iqamaMonths = JSONArray()
        repeat(12) { iqamaMonths.put(JSONObject()) }
        iqamaMonths.getJSONObject(0).put("26", JSONArray(listOf("+10", "+10", "15", "+5", "21:30")))
        return """<html><script>let confData = {"name":"Test Mosque","calendar":$months,"iqamaCalendar":$iqamaMonths,"times":["01:01","01:02","01:03","01:04","01:05"],"shuruq":"01:06"};</script></html>"""
    }

    private fun day(month: Int = 0, date: Int = 26) = Calendar.getInstance().apply {
        set(2026, month, date, 12, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }

    @Test fun parsesTheRequestedDateFromCalendarNotConfTimes() {
        val d = PrayerParser.fromMawaqit(html(), day(), "2026-01-26", 0L, mosqueUrl)
        assertNotNull(d)
        assertEquals(listOf("fajr", "sunrise", "dhuhr", "asr", "maghrib", "isha"), d!!.prayers.map { it.id })
        assertEquals(listOf("05:30", "07:40", "12:45", "15:50", "18:20", "20:00"), d.prayers.map { it.time })
        assertEquals("Test Mosque", d.mosque)
        assertEquals(mosqueUrl, d.mosqueUrl)
        assertEquals("mawaqit", d.source)
    }

    @Test fun parsesOnlyMosqueIqamaValues() {
        val d = PrayerParser.fromMawaqit(html(), day(), "2026-01-26", 0L, mosqueUrl)!!
        assertEquals("05:40", d.prayers[0].iqama)
        assertEquals("12:55", d.prayers[2].iqama)
        assertEquals("16:05", d.prayers[3].iqama)
        assertEquals("21:30", d.prayers[5].iqama)
        assertNull(d.prayers[1].iqama)
    }

    @Test fun missingDateRowOrCalendarReturnsNull() {
        assertNull(PrayerParser.fromMawaqit("<html></html>", day(), "2026-01-26", 0L, mosqueUrl))
        val noTomorrow = html().replace("\"27\":[\"05:31\",\"07:39\",\"12:45\",\"15:51\",\"18:21\",\"20:01\"]", "")
        assertNull(PrayerParser.fromMawaqit(noTomorrow, day(date = 27), "2026-01-27", 0L, mosqueUrl))
    }

    @Test fun rejectsChronologicallyInvalidCalendarRows() {
        val malformed = html().replace("15:50", "12:30")
        assertNull(PrayerParser.fromMawaqit(malformed, day(), "2026-01-26", 0L, mosqueUrl))
        val badSunrise = html().replace("07:40", "05:00")
        assertNull(PrayerParser.fromMawaqit(badSunrise, day(), "2026-01-26", 0L, mosqueUrl))
    }

    @Test fun normTime() {
        assertEquals("05:03", PrayerParser.normTime("5:03"))
        assertEquals("19:45", PrayerParser.normTime("19:45 (CET)"))
        assertNull(PrayerParser.normTime("25:00"))
        assertNull(PrayerParser.normTime("abc"))
    }

    @Test fun iqamaRelativeValueComesFromMosqueAndWrapsMidnight() {
        assertEquals("00:10", PrayerParser.iqamaFor("23:50", "+20"))
        assertNull(PrayerParser.iqamaFor("23:50", "not-a-value"))
    }

    @Test fun nextPrayerRequiresTomorrowCalendarData() {
        val today = listOf(Prayer("fajr", "05:30", null), Prayer("dhuhr", "12:45", null), Prayer("isha", "20:00", null))
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 26, 21, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertNull(NextPrayer.compute(today, null, now))
        val tomorrow = listOf(Prayer("fajr", "05:31", null))
        val next = NextPrayer.compute(today, tomorrow, now)!!
        assertEquals(0, next.index)
        assertEquals(true, next.tomorrow)
        assertEquals(31, Calendar.getInstance().apply { timeInMillis = next.targetMs }.get(Calendar.MINUTE))
    }
}
