// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohdev.alathan.core.Fmt
import com.mohdev.alathan.core.Settings
import com.mohdev.alathan.core.Tri
import com.mohdev.alathan.data.DayTimes
import com.mohdev.alathan.data.DatedPrayerRows
import com.mohdev.alathan.data.OccasionCalendar
import com.mohdev.alathan.data.PersonalOccasion
import com.mohdev.alathan.data.PersonalOccasions
import java.util.Locale

internal data class CountdownRow(val label: String, val value: String, val estimated: Boolean = false)

internal val eventNames = mapOf(
    "ramadan" to Tri("رمضان", "Ramadan", "Ramadan"),
    "fitr" to Tri("عيد الفطر", "Eid al-Fitr", "Fest des Fastenbrechens"),
    "adha" to Tri("عيد الأضحى", "Eid al-Adha", "Opferfest"),
    "dhul10" to Tri("العشر من ذي الحجة", "First ten days of Dhul Hijjah", "Erste zehn Tage des Dhul-Hiddscha"),
    "arafah" to Tri("يوم عرفة", "Day of Arafah", "Tag von Arafat"),
    "hijriNewYear" to Tri("رأس السنة الهجرية", "Hijri new year", "Islamisches Neujahr"),
    "ashura" to Tri("عاشوراء", "Ashura", "Aschura"),
    "last10" to Tri("العشر الأواخر من رمضان", "Last ten days of Ramadan", "Letzte zehn Tage des Ramadan"),
    "whiteDays" to Tri("الأيام البيض", "White days", "Weiße Tage"),
)

private val hijriMonths = listOf(
    Tri("محرّم", "Muharram", "Muharram"), Tri("صفر", "Safar", "Safar"),
    Tri("ربيع الأول", "Rabi I", "Rabi I"), Tri("ربيع الآخر", "Rabi II", "Rabi II"),
    Tri("جمادى الأولى", "Jumada I", "Dschumada I"), Tri("جمادى الآخرة", "Jumada II", "Dschumada II"),
    Tri("رجب", "Rajab", "Radschab"), Tri("شعبان", "Sha'ban", "Schaban"),
    Tri("رمضان", "Ramadan", "Ramadan"), Tri("شوّال", "Shawwal", "Schawwal"),
    Tri("ذو القعدة", "Dhul Qa'dah", "Dhul-Kada"), Tri("ذو الحجة", "Dhul Hijjah", "Dhul-Hiddscha"),
)

internal fun hijriAdjustment(day: DayTimes?): Int =
    Settings.str("hijriCorrection").toIntOrNull()?.coerceIn(-2, 2) ?: day?.hijriAdjustment ?: 0

internal fun estimatedHijriLine(now: Long, lang: String, arabic: Boolean, adjustment: Int): String {
    val h = OccasionCalendar.date(now, adjustment)
    return Fmt.digits("≈ ${h.day} ${hijriMonths[h.month - 1].get(lang)} ${h.year}" + if (lang == "ar") " هـ" else " AH", arabic)
}

/** Only today's verified row supplies mosque adjustment / forced day. */
internal fun mosqueHijriLine(now: Long, lang: String, arabic: Boolean, adjustment: Int, day: DayTimes?): String {
    val h = OccasionCalendar.mosqueDate(now, adjustment, day?.hijriDateForceTo30 == true)
    val estimated = day?.hijriAdjustment == null || day.hijriDateForceTo30 == null || day.stale || Settings.str("hijriCorrection") != "auto"
    return Fmt.digits((if (estimated) "≈ " else "") + "${h.day} ${hijriMonths[h.month - 1].get(lang)} ${h.year}" + if (lang == "ar") " هـ" else " AH", arabic)
}

private fun duration(at: Long, now: Long): String {
    val seconds = ((at - now + 999L) / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
}

internal fun occasionRows(now: Long, lang: String, arabic: Boolean, day: DayTimes?, tomorrow: DayTimes?, mosqueUrl: String, adjustment: Int, personalEvents: List<PersonalOccasion>): List<CountdownRow> {
    if (!Settings.bool("showOccasionStrip")) return emptyList()
    fun tr(ar: String, en: String, de: String) = Tri(ar, en, de).get(lang)
    fun digits(s: String) = Fmt.digits(s, arabic)
    val todayHijri = OccasionCalendar.date(now, adjustment)
    val inRamadan = DatedPrayerRows.ramadanAt(day, mosqueUrl, now, adjustment)
    val fastingMode = Settings.str("ramadanMode")
    val fasting = fastingMode == "on" || (fastingMode == "auto" && inRamadan)
    val rows = mutableListOf<CountdownRow>()
    if (fasting) {
        DatedPrayerRows.fastingTarget(day, tomorrow, mosqueUrl, now)?.let { target ->
            val label = when (target.key) {
                "imsak" -> tr("باقي على الإمساك (المسجد)", "Until imsak (mosque)", "Bis Imsak (Moschee)")
                "iftar" -> tr("باقي على الإفطار", "Until iftar", "Bis Iftar")
                else -> tr("باقي للفجر", "Until Fajr", "Bis Fadschr")
            }
            val enabled = if (target.key == "iftar") Settings.bool("showMaghribCounter") else Settings.bool("showFajrCounter")
            if (enabled) rows.add(CountdownRow(if (fastingMode == "on") "$label · " + tr("معاينة", "Preview", "Vorschau") else label, digits(duration(target.at, now))))
        }
    } else if (!Settings.bool("prayerCountersRamadanOnly") || inRamadan) {
        listOf("fajr" to "showFajrCounter", "maghrib" to "showMaghribCounter").forEach { (id, setting) ->
            if (Settings.bool(setting)) DatedPrayerRows.next(day, tomorrow, id, mosqueUrl, now)?.let { at ->
                val label = if (id == "fajr") tr("باقي للفجر", "Until Fajr", "Bis Fadschr") else tr("باقي للمغرب", "Until Maghrib", "Bis Maghrib")
                rows.add(CountdownRow(label, digits(duration(at, now))))
            }
        }
    }
    // Personal dates are explicitly entered by the user; no estimated calendar label.
    for ((event, target) in PersonalOccasions.upcoming(personalEvents, now)) {
        val seconds = ((target - now + 999L) / 1000L).coerceAtLeast(0L)
        val days = seconds / 86_400L
        val value = if (days == 0L) duration(target, now) else {
            val label = when (lang) {
                "ar" -> "$days يوم"
                "de" -> "$days " + if (days == 1L) "Tag" else "Tage"
                else -> "$days " + if (days == 1L) "day" else "days"
            }
            "$label · " + String.format(Locale.US, "%02d:%02d:%02d", seconds / 3600 % 24, seconds / 60 % 60, seconds % 60)
        }
        rows.add(CountdownRow(event.title, digits(value)))
    }
    for (event in OccasionCalendar.events) {
        if (!Settings.bool("occasion_${event.key}")) continue
        if (event.key == "ramadan" && todayHijri.month == 9) {
            rows.add(CountdownRow(eventNames.getValue(event.key).get(lang), tr("الشهر الحالي", "Current month", "Aktueller Monat"), true))
            continue
        }
        val left = OccasionCalendar.daysUntil(event, now, adjustment)
        val window = when (event.key) {
            "ramadan", "fitr", "adha" -> 366
            "whiteDays" -> 3
            else -> Settings.int("occasionWindow")
        }
        if (left > window) continue
        val value = when {
            left == 0 -> if (event.duration > 1) tr("جارية", "Ongoing", "Laufend") else tr("اليوم", "Today", "Heute")
            lang == "ar" -> "$left يوم"
            lang == "de" -> "$left " + if (left == 1) "Tag" else "Tage"
            else -> "$left " + if (left == 1) "day" else "days"
        }
        rows.add(CountdownRow(eventNames.getValue(event.key).get(lang), digits(value), true))
    }
    return rows
}

/** One calm rotating row on TV; a full readable list on compact displays. */
@Composable
internal fun OccasionStrip(rows: List<CountdownRow>, now: Long, lang: String, compact: Boolean, modifier: Modifier = Modifier, tablet: Boolean = false, columns: Int = 1) {
    if (rows.isEmpty()) return
    val shape = RoundedCornerShape(Settings.int("corner").coerceIn(0, 40).dp)
    val accent = Color(0xFFF4C95D)
    val visible = if (compact) rows else listOf(rows[((now / 8_000L) % rows.size).toInt()])
    Column(modifier.fillMaxWidth().background(Color(0x66070D18), shape)
        .border(1.dp, Color.White.copy(alpha = .12f), shape).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)) {
        if (columns > 1) {
            visible.chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.forEach { item ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(item.label + if (item.estimated) " ≈" else "", color = Color.White,
                                fontSize = 18.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Text(item.value, color = accent, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else visible.forEach { row ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(row.label, color = Color.White, fontSize = if (tablet) 18.sp else if (compact) 14.sp else 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (row.estimated) Text(Tri("تقديري حسب التقويم الهجري", "Estimated Hijri calendar date", "Geschätztes Hidschri-Datum").get(lang),
                        color = Color.White.copy(alpha = .7f), fontSize = if (tablet) 13.sp else 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(row.value, color = accent, fontSize = if (tablet) 21.sp else if (compact) 16.sp else 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}
