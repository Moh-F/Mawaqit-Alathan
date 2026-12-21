// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

object PrayerParser {
    fun normTime(s: String?): String? {
        val m = Regex("""([0-9]{1,2}):([0-9]{2})""").find(s ?: return null) ?: return null
        val h = m.groupValues[1].toInt()
        val mi = m.groupValues[2].toInt()
        if (h > 23 || mi > 59) return null
        return String.format(Locale.US, "%02d:%02d", h, mi)
    }
    private fun minuteOf(hhmm: String): Int {
        val (h, m) = hhmm.split(":").map { it.toInt() }
        return h * 60 + m
    }
    private fun addMinutes(hhmm: String, plus: Int): String {
        val (h, m) = hhmm.split(":").map { it.toInt() }
        val total = ((h * 60 + m + plus) % 1440 + 1440) % 1440
        return String.format(Locale.US, "%02d:%02d", total / 60, total % 60)
    }
    /** Relative iqama values are converted only when supplied by the mosque's iqama calendar. */
    fun iqamaFor(prayerTime: String, v: String?): String? {
        val t = v?.trim().orEmpty()
        if (t.isEmpty()) return null
        if (t.contains(":")) return normTime(t)
        val n = t.removePrefix("+").toIntOrNull() ?: return null
        if (n !in 0..600) return null
        return addMinutes(prayerTime, n)
    }
    fun extractConfData(html: String): JSONObject? {
        val start = Regex("""\bconfData\s*=\s*\{""").find(html)?.range?.last ?: return null
        var depth = 0
        var inStr = false
        var esc = false
        for (i in start until html.length) {
            val c = html[i]
            if (inStr) {
                if (esc) esc = false else if (c.code == 92) esc = true else if (c == '"') inStr = false
            } else when (c) {
                '"' -> inStr = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return runCatching { JSONObject(html.substring(start, i + 1)) }.getOrNull()
                }
            }
        }
        return null
    }
    /** calendar[month-1][day] = [fajr, sunrise, dhuhr, asr, maghrib, isha]. */
    fun fromMawaqit(html: String, dateCal: Calendar, date: String, now: Long, mosqueUrl: String): DayTimes? {
        val literal = extractConfData(html)
        if (literal != null) fromConfig(literal, dateCal, date, now, mosqueUrl)?.let { return it }
        val encoded = MawaqitPagePayload.payload(html) ?: return null
        val conf = MawaqitPagePayload.decode(encoded) ?: return null
        return fromConfig(conf, dateCal, date, now, mosqueUrl)
    }

    /** Read exclusively the calendar row for the requested date, not the page's transient times. */
    internal fun fromConfig(conf: JSONObject, dateCal: Calendar, date: String, now: Long, mosqueUrl: String): DayTimes? {
        val calendar = conf.optJSONArray("calendar") ?: return null
        if (calendar.length() != 12) return null
        val month = calendar.optJSONObject(dateCal.get(Calendar.MONTH)) ?: return null
        val row = month.optJSONArray(dateCal.get(Calendar.DAY_OF_MONTH).toString()) ?: return null
        if (row.length() != 5 && row.length() != 6) return null
        val rowTimes = (0 until row.length()).map { normTime(row.optString(it)) ?: return null }
        // Reject malformed rows, including a sunrise value outside its chronological position.
        if ((1 until rowTimes.size).any { minuteOf(rowTimes[it]) <= minuteOf(rowTimes[it - 1]) }) return null
        val prayerTimes = if (rowTimes.size == 6) listOf(rowTimes[0], rowTimes[2], rowTimes[3], rowTimes[4], rowTimes[5]) else rowTimes
        val iqRow: JSONArray? = runCatching {
            conf.optJSONArray("iqamaCalendar")?.optJSONObject(dateCal.get(Calendar.MONTH))
                ?.optJSONArray(dateCal.get(Calendar.DAY_OF_MONTH).toString())
        }.getOrNull()
        fun iqAt(index: Int): String? = iqRow?.optString(index)?.let { iqamaFor(prayerTimes[index], it) }
        val prayers = if (rowTimes.size == 6) listOf(
            Prayer("fajr", rowTimes[0], iqAt(0)), Prayer("sunrise", rowTimes[1], null),
            Prayer("dhuhr", rowTimes[2], iqAt(1)), Prayer("asr", rowTimes[3], iqAt(2)),
            Prayer("maghrib", rowTimes[4], iqAt(3)), Prayer("isha", rowTimes[5], iqAt(4)))
        else listOf(
            Prayer("fajr", rowTimes[0], iqAt(0)), Prayer("dhuhr", rowTimes[1], iqAt(1)),
            Prayer("asr", rowTimes[2], iqAt(2)), Prayer("maghrib", rowTimes[3], iqAt(3)),
            Prayer("isha", rowTimes[4], iqAt(4)))
        val name = conf.optString("name", "").ifBlank { conf.optString("label", "") }.ifBlank { null }
        val jumua = normTime(conf.optString("jumua", ""))
        // Optional mosque-supplied calendar metadata; never alters any prayer row.
        val hijri = conf.opt("hijriAdjustment")?.toString()?.toIntOrNull()?.takeIf { it in -2..2 }
        val imsak = conf.opt("imsakNbMinBeforeFajr")?.toString()?.toIntOrNull()?.takeIf { it in 1..60 }
        return DayTimes(date, prayers, "mawaqit", name, jumua, now, mosqueUrl,
            hijriAdjustment = hijri, imsakBeforeFajr = imsak,
            hijriDateForceTo30 = parseMosqueBoolean(conf.opt("hijriDateForceTo30")))
    }
}
