// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import com.mohdev.alathan.core.Fmt
import com.mohdev.alathan.core.Tri
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Display-only calendar formatting. Never changes the mosque date or prayer-time calculations. */
internal object BoardDatePolicy {
    const val FLIP_MS = 10_000L

    private fun format(pattern: String, locale: Locale, now: Long, zone: TimeZone): String =
        SimpleDateFormat(pattern, locale).apply { timeZone = zone }.format(Date(now))

    fun gregorian(now: Long, lang: String, arabicDigits: Boolean, mode: String,
        zone: TimeZone = TimeZone.getDefault()): String {
        val locale = Locale.forLanguageTag(lang)
        val numeric = mode == "numeric" || (mode == "alternating" && (now / FLIP_MS) % 2L != 0L)
        if (!numeric) return Fmt.digits(format("EEEE d MMMM yyyy", locale, now, zone), arabicDigits)
        val weekday = format("EEEE", locale, now, zone)
        val date = Fmt.digits(format("dd.MM.yyyy", Locale.US, now, zone), arabicDigits)
        // Keep the numeric day-month-year order even in Arabic RTL.
        return if (lang == "ar") "$weekday \u2066$date\u2069" else "$weekday $date"
    }

    fun dayKey(now: Long, zone: TimeZone): String = format("yyyy-MM-dd", Locale.US, now, zone)

    fun forecastLabel(date: String, now: Long, lang: String, arabicDigits: Boolean, zone: TimeZone): String {
        val today = dayKey(now, zone)
        val tomorrow = Calendar.getInstance(zone).apply { timeInMillis = now; add(Calendar.DAY_OF_YEAR, 1) }
        return when (date) {
            today -> Tri("اليوم", "Today", "Heute").get(lang)
            dayKey(tomorrow.timeInMillis, zone) -> Tri("غداً", "Tomorrow", "Morgen").get(lang)
            else -> {
                val utc = TimeZone.getTimeZone("UTC")
                val parsed = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    isLenient = false
                    timeZone = utc
                }.parse(date) }.getOrNull()
                parsed?.let { format("EEEE", Locale.forLanguageTag(lang), it.time, utc) }
                    ?: Fmt.digits(date, arabicDigits)
            }
        }
    }
}
