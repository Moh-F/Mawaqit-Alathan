// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

/** A user-entered local wall-clock date/time, independent of the prayer timetable. */
internal data class PersonalOccasion(val id: String, val title: String, val dateTime: String, val enabled: Boolean = true)

internal object PersonalOccasions {
    const val MAX_EVENTS = 20
    const val MAX_TITLE = 80
    private val idPattern = Regex("[A-Za-z0-9_-]{1,64}")
    private val datePattern = Regex("([0-9]{4})-([0-9]{2})-([0-9]{2})[ T]([0-9]{2}):([0-9]{2})")
    private val utc = TimeZone.getTimeZone("UTC")

    fun normalizeDateTime(raw: String): String? {
        val ascii = raw.trim().map { c ->
            when (c) {
                in '٠'..'٩' -> '0' + (c - '٠')
                in '۰'..'۹' -> '0' + (c - '۰')
                else -> c
            }
        }.joinToString("").replace('T', ' ')
        return ascii.takeIf { target(it, utc) != null }
    }

    /** Reject nonexistent local times, e.g. the skipped DST hour; never roll to a different date. */
    fun target(dateTime: String, zone: TimeZone = TimeZone.getDefault()): Long? {
        val match = datePattern.matchEntire(dateTime) ?: return null
        val (year, month, day, hour, minute) = match.destructured.toList().map { it.toInt() }
        if (year !in 1900..9999 || month !in 1..12 || day !in 1..31 || hour !in 0..23 || minute !in 0..59) return null
        return runCatching {
            GregorianCalendar(zone, Locale.US).apply {
                clear()
                isLenient = false
                set(year, month - 1, day, hour, minute, 0)
            }.timeInMillis
        }.getOrNull()
    }

    fun create(id: String, title: String, dateTime: String, enabled: Boolean): PersonalOccasion? {
        val name = title.trim()
        if (!idPattern.matches(id) || name.isEmpty() || name.length > MAX_TITLE || name.any { it.isISOControl() }) return null
        val normalized = normalizeDateTime(dateTime) ?: return null
        return PersonalOccasion(id, name, normalized, enabled)
    }

    fun encode(events: List<PersonalOccasion>): String = JSONArray().also { arr ->
        events.forEach { arr.put(JSONObject().put("id", it.id).put("title", it.title).put("dateTime", it.dateTime).put("enabled", it.enabled)) }
    }.toString()

    /** All-or-nothing validation: a bad edit must not erase the existing list. */
    fun decode(raw: String): List<PersonalOccasion>? = runCatching {
        require(raw.length <= 16_000)
        val arr = JSONArray(raw)
        require(arr.length() <= MAX_EVENTS)
        val events = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val id = o.get("id") as? String ?: error("id")
            val title = o.get("title") as? String ?: error("title")
            val date = o.get("dateTime") as? String ?: error("date")
            val enabled = o.get("enabled") as? Boolean ?: error("enabled")
            requireNotNull(create(id, title, date, enabled))
        }
        require(events.map { it.id }.toSet().size == events.size)
        events
    }.getOrNull()

    fun upcoming(events: List<PersonalOccasion>, now: Long, zone: TimeZone = TimeZone.getDefault()): List<Pair<PersonalOccasion, Long>> =
        events.mapNotNull { event ->
            if (!event.enabled) null else target(event.dateTime, zone)?.takeIf { it > now }?.let { event to it }
        }.sortedBy { it.second }
}

/** Generic keys, not localized messages: each candidate can be tested independently of Compose. */
internal data class EveningCandidate(val id: String, val eventKey: String? = null, val personalTitle: String? = null, val personalTime: String? = null, val estimated: Boolean = false)

internal object EveningPlanner {
    const val DISPLAY_MS = 90_000L
    private const val START_MS = 5 * 60_000L
    private const val END_MS = 4 * 3_600_000L

    /** Same evening window as Tizen, based on the configured mosque's actual dated Maghrib. */
    fun candidates(
        day: DayTimes?, mosqueUrl: String, now: Long, adjustment: Int,
        enabledEvents: Set<String>, mondayThursday: Boolean, personalEvents: List<PersonalOccasion>,
        zone: TimeZone = TimeZone.getDefault(),
    ): List<EveningCandidate> {
        val row = DatedPrayerRows.match(day, mosqueUrl, now, zone = zone) ?: return emptyList()
        val maghrib = DatedPrayerRows.prayerAt(row, "maghrib", now, 0, zone) ?: return emptyList()
        if (now - maghrib !in START_MS..END_MS) return emptyList()
        val tomorrow = GregorianCalendar(zone, Locale.US).apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, 1)
        }
        val hijri = OccasionCalendar.date(tomorrow.timeInMillis, adjustment, zone)
        val out = mutableListOf<EveningCandidate>()
        for (event in OccasionCalendar.events) {
            if (event.key !in enabledEvents) continue
            if ((event.monthly || hijri.month == event.month) && hijri.day == event.day)
                out.add(EveningCandidate("hijri:${event.key}", eventKey = event.key, estimated = true))
        }
        if ("ashura" in enabledEvents && hijri.month == 1 && hijri.day == 9)
            out.add(EveningCandidate("hijri:tasua", eventKey = "tasua", estimated = true))
        if (mondayThursday) {
            when (tomorrow.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> out.add(EveningCandidate("weekly:monday", eventKey = "monday"))
                Calendar.THURSDAY -> out.add(EveningCandidate("weekly:thursday", eventKey = "thursday"))
            }
        }
        val tomorrowKey = DatedPrayerRows.dateKey(now, 1, zone)
        for ((event, _) in PersonalOccasions.upcoming(personalEvents, now, zone)) {
            if (event.dateTime.startsWith("$tomorrowKey "))
                out.add(EveningCandidate("personal:${event.id}", personalTitle = event.title, personalTime = event.dateTime.substring(11)))
        }
        return out
    }

    fun nextUnshown(candidates: List<EveningCandidate>, shown: Set<String>): EveningCandidate? =
        candidates.firstOrNull { it.id !in shown }
}
