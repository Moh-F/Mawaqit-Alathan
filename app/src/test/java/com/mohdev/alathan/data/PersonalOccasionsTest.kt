// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

class PersonalOccasionsTest {
    private val zone = TimeZone.getTimeZone("Europe/Berlin")
    private val mosque = "https://mawaqit.net/en/example-mosque"
    private fun at(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long =
        GregorianCalendar(zone, Locale.US).apply {
            clear()
            set(y, m - 1, d, h, min)
        }.timeInMillis

    private fun row(date: String = "2027-02-07", url: String = mosque) =
        DayTimes(date, listOf(Prayer("fajr", "06:10", null), Prayer("maghrib", "17:45", null)),
            "mawaqit", "Mosque", null, 0L, url)

    @Test fun validatesDatesAndRoundTripsUnicodeTitlesWithoutChangingThem() {
        val event = PersonalOccasions.create("test-1", "موعد & <مهم>", "٢٠٢٧-٠٢-٠٨ ١٠:٣٠", true)!!
        assertEquals("2027-02-08 10:30", event.dateTime)
        assertEquals(listOf(event), PersonalOccasions.decode(PersonalOccasions.encode(listOf(event))))
        assertEquals("2027-02-08 10:30", PersonalOccasions.normalizeDateTime("2027-02-08T10:30"))
        assertNull(PersonalOccasions.create("x", " ", "2027-02-08 10:30", true))
        assertNull(PersonalOccasions.create("x", "test", "2027-02-29 10:30", true))
        assertNull(PersonalOccasions.create("x", "test", "2027-02-08 24:00", true))
        assertNull(PersonalOccasions.create("x", "test\nname", "2027-02-08 10:30", true))
        assertNull(PersonalOccasions.target("2027-03-28 02:30", zone))
        assertEquals(at(2027, 3, 28, 3, 30), PersonalOccasions.target("2027-03-28 03:30", zone))
    }

    @Test fun rejectsInvalidOrDuplicateListAtomicallyAndLimitsSize() {
        val event = PersonalOccasion("x", "Appointment", "2027-02-08 10:30")
        assertNull(PersonalOccasions.decode(PersonalOccasions.encode(listOf(event, event))))
        assertNull(PersonalOccasions.decode(PersonalOccasions.encode((1..21).map { event.copy(id = "e$it") })))
        val malformed = JSONArray(PersonalOccasions.encode(listOf(event))).apply {
            put(JSONObject().put("id", "bad").put("title", "Incomplete"))
        }
        assertNull(PersonalOccasions.decode(malformed.toString()))
        assertEquals(emptyList<PersonalOccasion>(), PersonalOccasions.decode("[]"))
    }

    @Test fun upcomingIncludesOnlyEnabledFutureEventsInOrder() {
        val events = listOf(
            PersonalOccasion("b", "Later", "2027-02-09 12:00"),
            PersonalOccasion("off", "Disabled", "2027-02-08 12:00", false),
            PersonalOccasion("a", "Soon", "2027-02-08 10:30"),
            PersonalOccasion("past", "Past", "2027-02-07 15:00"),
            PersonalOccasion("now", "Exact boundary", "2027-02-07 18:00"),
        )
        val upcoming = PersonalOccasions.upcoming(events, at(2027, 2, 7, 18), zone)
        assertEquals(listOf("a", "b"), upcoming.map { it.first.id })
        assertEquals(at(2027, 2, 8, 10, 30), upcoming.first().second)
    }

    @Test fun eveningReminderRequiresExactRowAndMaghribWindow() {
        val event = PersonalOccasion("x", "Appointment", "2027-02-08 10:30")
        fun candidates(now: Long, day: DayTimes? = row()) =
            EveningPlanner.candidates(day, mosque, now, 0, setOf("ramadan"), true, listOf(event), zone)
        assertTrue(candidates(at(2027, 2, 7, 17, 49)).isEmpty())
        assertTrue(candidates(at(2027, 2, 7, 21, 46)).isEmpty())
        assertTrue(candidates(at(2027, 2, 7, 18), row("2027-02-06")).isEmpty())
        assertTrue(candidates(at(2027, 2, 7, 18), row(url = "https://mawaqit.net/other")).isEmpty())
        assertTrue(candidates(at(2027, 2, 7, 18), null).isEmpty())
        val result = candidates(at(2027, 2, 7, 17, 50))
        assertEquals(listOf("hijri:ramadan", "weekly:monday", "personal:x"), result.map { it.id })
        assertTrue(result.first().estimated)
        assertFalse(result.last().estimated)
        assertEquals("10:30", result.last().personalTime)
        assertEquals(result[1], EveningPlanner.nextUnshown(result, setOf(result[0].id)))
        assertNull(EveningPlanner.nextUnshown(result, result.map { it.id }.toSet()))
    }

    @Test fun remindersRespectDisabledEventsAndNextDayOnly() {
        val events = listOf(
            PersonalOccasion("enabled", "Tomorrow", "2027-02-08 09:00"),
            PersonalOccasion("off", "Disabled", "2027-02-08 09:00", false),
            PersonalOccasion("later", "Later", "2027-02-09 09:00"),
        )
        val result = EveningPlanner.candidates(row(), mosque, at(2027, 2, 7, 18), 0, emptySet(), false, events, zone)
        assertEquals(listOf("personal:enabled"), result.map { it.id })
        val white = EveningPlanner.candidates(row("2027-02-19"), mosque, at(2027, 2, 19, 18), 0, setOf("whiteDays"), false, emptyList(), zone)
        assertEquals(listOf("hijri:whiteDays"), white.map { it.id })
    }
}
