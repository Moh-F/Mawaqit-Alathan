// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class MosqueHijriDateTest {
    @Test fun kuwaitiDateAndMosqueAdjustment() {
        val zone = TimeZone.getTimeZone("Europe/Berlin")
        val noon = Calendar.getInstance(zone).apply {
            clear()
            set(2026, Calendar.DECEMBER, 21, 12, 0)
        }.timeInMillis
        assertEquals(HijriDate(1448, 7, 12), OccasionCalendar.mosqueDate(noon, 0, false, zone))
        assertEquals(HijriDate(1448, 7, 11), OccasionCalendar.mosqueDate(noon, -1, false, zone))
        assertEquals(HijriDate(1448, 7, 13), OccasionCalendar.mosqueDate(noon, 1, false, zone))
        assertEquals(HijriDate(1448, 7, 30), OccasionCalendar.mosqueDate(noon, 0, true, zone))
    }
}
