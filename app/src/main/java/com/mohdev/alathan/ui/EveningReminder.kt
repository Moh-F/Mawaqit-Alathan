// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohdev.alathan.core.Fmt
import com.mohdev.alathan.core.Settings
import com.mohdev.alathan.core.Stats
import com.mohdev.alathan.core.Tri
import com.mohdev.alathan.data.DayTimes
import com.mohdev.alathan.data.DatedPrayerRows
import com.mohdev.alathan.data.EveningCandidate
import com.mohdev.alathan.data.EveningPlanner
import com.mohdev.alathan.data.OccasionCalendar
import com.mohdev.alathan.data.PersonalOccasion
import kotlinx.coroutines.delay

internal data class EveningMessage(val title: String, val estimated: Boolean)

private fun reminderTitle(candidate: EveningCandidate, lang: String, arabic: Boolean, h24: Boolean): String {
    candidate.personalTitle?.let { title ->
        val time = candidate.personalTime?.let { Fmt.time(it, h24, lang, arabic) }
        return if (time == null) title else "$title · $time"
    }
    val name = when (candidate.eventKey) {
        "tasua" -> Tri("تاسوعاء", "Tasua", "Tasua")
        "monday" -> Tri("الاثنين", "Monday", "Montag")
        "thursday" -> Tri("الخميس", "Thursday", "Donnerstag")
        else -> candidate.eventKey?.let { eventNames[it] }
    }
    return name?.get(lang).orEmpty()
}

/** No notification permission, alarm, receiver, or background task. Only a visible board
 * can show and mark a reminder as displayed. The date-scoped seen set survives app restarts.
 */
@Composable
internal fun rememberEveningReminder(
    day: DayTimes?, mosqueUrl: String, adjustment: Int, personalEvents: List<PersonalOccasion>,
    lang: String, arabic: Boolean, h24: Boolean,
): EveningMessage? {
    val context = LocalContext.current
    val enabled = Settings.bool("eveningReminders") && AppState.isForeground &&
        !AppState.settingsOpen && !AppState.showLog && AppState.update == null && !Stats.blocked && Stats.message == null
    val enabledEvents = OccasionCalendar.events.filter { Settings.bool("occasion_${it.key}") }.map { it.key }.toSet()
    val weekly = Settings.bool("remindMondayThursday")
    val personal = if (Settings.bool("remindPersonalOccasions")) personalEvents else emptyList()
    var active by remember { mutableStateOf<EveningMessage?>(null) }
    val prefs = remember(context) { context.getSharedPreferences("evening_reminders", android.content.Context.MODE_PRIVATE) }

    LaunchedEffect(enabled, day, mosqueUrl, adjustment, enabledEvents, weekly, personal, lang, arabic, h24) {
        active = null
        if (!enabled || day == null) return@LaunchedEffect
        while (true) {
            // The Activity can be paused while a composition is retained; recheck live state
            // before marking anything seen, even if a recomposition has not happened yet.
            if (!AppState.isForeground || AppState.settingsOpen || AppState.showLog || AppState.update != null ||
                Stats.blocked || Stats.message != null || !Settings.bool("eveningReminders") ||
                Settings.str("mosqueUrl").trim() != mosqueUrl) {
                active = null
                delay(15_000L)
                continue
            }
            val now = System.currentTimeMillis()
            val key = DatedPrayerRows.dateKey(now)
            val shown = if (prefs.getString("date", null) == key) prefs.getStringSet("seen", emptySet()).orEmpty().toSet() else emptySet()
            val candidates = EveningPlanner.candidates(day, mosqueUrl, now, adjustment, enabledEvents, weekly, personal)
            val next = EveningPlanner.nextUnshown(candidates, shown)
            if (next != null) {
                val title = reminderTitle(next, lang, arabic, h24)
                prefs.edit().putString("date", key).putStringSet("seen", shown + next.id).apply()
                active = EveningMessage(title, next.estimated)
                delay(EveningPlanner.DISPLAY_MS)
                active = null
            } else {
                delay(15_000L)
            }
        }
    }
    return active.takeIf { enabled }
}

/** Non-modal banner; it takes the ticker's space on TV and never covers prayer cards. */
@Composable
internal fun EveningReminderBanner(message: EveningMessage, lang: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Settings.int("corner").coerceIn(0, 40).dp)
    val accent = Color(0xFFF4C95D)
    Column(modifier.fillMaxWidth().background(Color(0xCC18251D), shape)
        .border(1.dp, accent.copy(alpha = .7f), shape).padding(horizontal = 12.dp, vertical = 7.dp)) {
        Text(Tri("تذكير · غداً", "Reminder · tomorrow", "Erinnerung · morgen").get(lang),
            color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(message.title, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (message.estimated) Text(Tri("تقديري حسب التقويم الهجري", "Estimated Hijri calendar date", "Geschätztes Hidschri-Datum").get(lang),
            color = Color.White.copy(alpha = .8f), fontSize = 11.sp)
    }
}
