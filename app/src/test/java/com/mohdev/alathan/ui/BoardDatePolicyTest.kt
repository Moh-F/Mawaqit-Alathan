// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class BoardDatePolicyTest {
    private val berlin = TimeZone.getTimeZone("Europe/Berlin")
    private fun at(zone: TimeZone, year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0): Long =
        Calendar.getInstance(zone).apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }.timeInMillis

    @Test fun numericKeepsWeekdayAndDayMonthYearInEveryLanguage() {
        val now = at(berlin, 2026, 12, 21, 16)
        assertTrue(BoardDatePolicy.gregorian(now, "ar", false, "numeric", berlin).contains("21.12.2026"))
        assertTrue(BoardDatePolicy.gregorian(now, "ar", false, "numeric", berlin).contains("الاثنين"))
        assertTrue(BoardDatePolicy.gregorian(now, "ar", true, "numeric", berlin).contains("٢١.١٢.٢٠٢٦"))
        assertEquals("Monday 21.12.2026", BoardDatePolicy.gregorian(now, "en", false, "numeric", berlin))
        assertEquals("Montag 21.12.2026", BoardDatePolicy.gregorian(now, "de", false, "numeric", berlin))
    }

    @Test fun alternatesWithoutChangingTheDateOrClock() {
        val now = at(berlin, 2026, 12, 21, 16)
        val a = BoardDatePolicy.gregorian(now, "en", false, "alternating", berlin)
        val b = BoardDatePolicy.gregorian(now + BoardDatePolicy.FLIP_MS, "en", false, "alternating", berlin)
        assertNotEquals(a, b)
        assertEquals(setOf("Monday 21 December 2026", "Monday 21.12.2026"), setOf(a, b))
        assertEquals("Monday 21 December 2026", BoardDatePolicy.gregorian(now, "en", false, "long", berlin))
    }

    @Test fun forecastLabelsUseCityDateAcrossMidnightAndDst() {
        val late = at(berlin, 2026, 12, 21, 23, 59)
        assertEquals("اليوم", BoardDatePolicy.forecastLabel("2026-12-21", late, "ar", false, berlin))
        assertEquals("غداً", BoardDatePolicy.forecastLabel("2026-12-22", late, "ar", false, berlin))
        assertEquals("الأربعاء", BoardDatePolicy.forecastLabel("2026-12-23", late, "ar", false, berlin))
        val next = late + 120_000L
        assertEquals("Heute", BoardDatePolicy.forecastLabel("2026-12-22", next, "de", false, berlin))
        assertEquals("Morgen", BoardDatePolicy.forecastLabel("2026-12-23", next, "de", false, berlin))
        val dst = at(berlin, 2026, 3, 29, 23, 30)
        assertEquals("Tomorrow", BoardDatePolicy.forecastLabel("2026-03-30", dst, "en", false, berlin))
        val ny = TimeZone.getTimeZone("America/New_York")
        val cityNow = at(berlin, 2026, 12, 22, 1)
        assertEquals("Today", BoardDatePolicy.forecastLabel("2026-12-21", cityNow, "en", false, ny))
    }
}
