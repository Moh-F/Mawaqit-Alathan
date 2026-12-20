// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohdev.alathan.core.Fmt
import com.mohdev.alathan.core.Settings
import com.mohdev.alathan.data.DatedPrayerRows
import com.mohdev.alathan.data.NextPrayer
import com.mohdev.alathan.data.PersonalOccasions
import com.mohdev.alathan.data.PhotoCredit
import com.mohdev.alathan.data.Prayer
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

private enum class TileState { PAST, NEXT, FUTURE }
private val Gold = Color(0xFFF4C95D)
private val Glass = Color(0x66070D18)

@Composable
fun MainScreen() {
    val lang = Settings.lang()
    val arabic = Settings.str("digits") == "arabic"
    val h24 = Settings.bool("hour24")
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000 - now % 1000 + 10)
        }
    }
    var hint by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(20_000); hint = false }

    val weather = rememberWeather(lang)
    val photo = rememberBoardPhoto()
    var photoDetails by remember { mutableStateOf<PhotoCredit?>(null) }
    val mosqueUrl = Settings.str("mosqueUrl").trim()
    // Never use yesterday's row after midnight or another mosque's row during a settings change.
    val day = DatedPrayerRows.match(AppState.day, mosqueUrl, now)
    val tomorrowDay = DatedPrayerRows.match(AppState.tomorrow, mosqueUrl, now, 1)
    val adjustment = hijriAdjustment(day)
    val personalRaw = Settings.str("personalOccasions")
    val personalEvents = remember(personalRaw) { PersonalOccasions.decode(personalRaw).orEmpty() }
    val occasions = occasionRows(now, lang, arabic, day, tomorrowDay, mosqueUrl, adjustment, personalEvents)
    val reminder = rememberEveningReminder(day, mosqueUrl, adjustment, personalEvents, lang, arabic, h24)
    val allToday = day?.prayers.orEmpty()
    val today = allToday.filter { Settings.bool("showSunrise") || it.id != "sunrise" }
    val tomorrow = tomorrowDay?.prayers?.filter { Settings.bool("showSunrise") || it.id != "sunrise" }.orEmpty()
    val next = if (day != null) NextPrayer.compute(today, tomorrow.takeIf { tomorrowDay != null }, now) else null
    val list = if (next?.tomorrow == true) tomorrow else today
    val nextPrayer = next?.let { list.getOrNull(it.index) }

    val bg = Settings.color("bgColor")
    val brush = when {
        Settings.bool("dynamicSky") -> skyBrush(allToday, now, bg, Settings.color("bg2Color"))
        Settings.bool("bgGradient") -> Brush.verticalGradient(listOf(bg, Settings.color("bg2Color")))
        else -> SolidColor(bg)
    }
    val shift = if (Settings.bool("burnIn")) (((now / 60_000) % 5).toInt() - 2) * 2 else 0

    CompositionLocalProvider(LocalBoardPhoto provides (photo != null)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(brush)) {
            if (photo != null) BoardPhoto(photo, Modifier.fillMaxSize()) else StarField(Modifier.fillMaxSize())
            val compact = maxWidth < 700.dp || maxHeight > maxWidth
            Column(
                Modifier.fillMaxSize().padding(bottom = if (photo != null) 36.dp else 0.dp)
                    .padding(if (compact) 16.dp else Settings.int("screenPad").dp)
                    .offset(x = shift.dp, y = shift.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (day == null) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text((if (AppState.loading) Names.loading else Names.noData).get(lang), color = boardTextColor("mutedColor"), fontSize = 24.sp, textAlign = TextAlign.Center)
                    }
                    if (occasions.isNotEmpty()) OccasionStrip(occasions, now, lang, false, Modifier.widthIn(max = 580.dp).padding(bottom = 8.dp))
                    weather?.let { WeatherCard(it, lang, arabic, now, Modifier.widthIn(max = 340.dp).fillMaxWidth()) }
                } else if (compact) {
                    CompactBoard(now, lang, arabic, h24, day.mosque, day.jumua, allToday, list, next?.index ?: -1, next?.tomorrow == true, next?.targetMs, nextPrayer, hint, weather, occasions, adjustment, reminder)
                } else {
                    Column(Modifier.fillMaxWidth().then(if (weather != null || occasions.isNotEmpty() || reminder != null || photo != null) Modifier.verticalScroll(rememberScrollState()) else Modifier), horizontalAlignment = Alignment.CenterHorizontally) {
                        WideBoard(now, lang, arabic, h24, day.mosque, day.jumua, allToday, list, next?.index ?: -1, next?.tomorrow == true, next?.targetMs, nextPrayer, hint, weather, occasions, adjustment, reminder)
                    }
                }
            }
            photo?.let { frame ->
                PhotoCreditBar(frame.candidate.credit, lang, onClick = { photoDetails = frame.candidate.credit },
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).widthIn(max = (maxWidth - 120.dp).coerceAtLeast(120.dp)))
            }
            if (!AppState.settingsOpen) {
                IconButton(onClick = { AppState.settingsOpen = true }, modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                    Text("⚙", color = Gold, fontSize = 24.sp)
                }
            }
        }
    }
    photoDetails?.let { credit -> PhotoCreditDialog(credit, lang) { photoDetails = null } }
}

private const val MOON_SYNODIC_DAYS = 29.530588853
private const val MOON_EPOCH_JD = 2451550.1

private data class MoonState(val age: Double, val illumination: Float, val phaseIndex: Int)

private fun moonState(now: Long): MoonState {
    val julianDay = now / 86_400_000.0 + 2_440_587.5
    val age = ((julianDay - MOON_EPOCH_JD) % MOON_SYNODIC_DAYS + MOON_SYNODIC_DAYS) % MOON_SYNODIC_DAYS
    val illumination = ((1.0 - kotlin.math.cos(2.0 * Math.PI * age / MOON_SYNODIC_DAYS)) / 2.0).toFloat()
    val phaseIndex = when {
        age < 1.0 || age >= 28.5 -> 0
        age < 6.4 -> 1
        age < 8.4 -> 2
        age < 13.8 -> 3
        age < 15.8 -> 4
        age < 21.1 -> 5
        age < 23.1 -> 6
        else -> 7
    }
    return MoonState(age, illumination, phaseIndex)
}

@Composable
private fun MoonBadge(now: Long, lang: String) {
    val moon = remember(now / 60_000L) { moonState(now) }
    val glyph = listOf("🌑", "🌒", "🌓", "🌔", "🌕", "🌖", "🌗", "🌘")[moon.phaseIndex]
    val label = listOf(Names.moonNew, Names.moonWaxingCrescent, Names.moonFirstQuarter, Names.moonWaxingGibbous, Names.moonFull, Names.moonWaningGibbous, Names.moonLastQuarter, Names.moonWaningCrescent)[moon.phaseIndex].get(lang)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { moon.illumination },
                modifier = Modifier.fillMaxSize(),
                color = Gold,
                trackColor = Color.White.copy(alpha = .14f),
                strokeWidth = 2.dp,
            )
            Text(glyph, fontSize = 21.sp)
        }
        Column {
            Text(label, color = boardTextColor("mutedColor"), fontSize = 12.sp, maxLines = 1)
            Text("${(moon.illumination * 100).toInt()}%", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun skyBrush(prayers: List<Prayer>, now: Long, fallbackTop: Color, fallbackBottom: Color): Brush {
    fun minute(id: String): Int? {
        val value = prayers.firstOrNull { it.id == id }?.time ?: return null
        val parts = value.split(":")
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val min = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || min !in 0..59) return null
        return hour * 60 + min
    }
    val fajr = minute("fajr")
    val sunrise = minute("sunrise")
    val dhuhr = minute("dhuhr")
    val asr = minute("asr")
    val maghrib = minute("maghrib")
    val isha = minute("isha")
    if (fajr == null || sunrise == null || dhuhr == null || asr == null || maghrib == null || isha == null) {
        return Brush.verticalGradient(listOf(fallbackTop, fallbackBottom))
    }
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val current = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val phase = when {
        current < fajr || current >= isha -> "night"
        current < sunrise + 20 -> "dawn"
        current < dhuhr -> "morning"
        current < asr -> "day"
        current < maghrib - 35 -> "golden"
        current < maghrib + 30 -> "sunset"
        else -> "night"
    }
    val colors = when (phase) {
        "dawn" -> listOf(Color(0xFF1D1B4A), Color(0xFF5A3F78), Color(0xFFC27A7F))
        "morning" -> listOf(Color(0xFF0F4C6E), Color(0xFF2B86A0), Color(0xFF8FD0D6))
        "day" -> listOf(Color(0xFF0B5A54), Color(0xFF13826E), Color(0xFF5CB89A))
        "golden" -> listOf(Color(0xFF4A3110), Color(0xFF94601E), Color(0xFFE0A24A))
        "sunset" -> listOf(Color(0xFF2C1240), Color(0xFF8C2F45), Color(0xFFEF8A4C))
        else -> listOf(Color(0xFF1C2A63), Color(0xFF0A1233), Color(0xFF03061A))
    }
    return Brush.verticalGradient(colors)
}
@Composable
private fun StarField(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawCircle(
            brush = Brush.radialGradient(listOf(Color(0x224A79B8), Color.Transparent), center = Offset(w * .78f, h * .12f), radius = w * .42f),
            radius = w * .42f,
            center = Offset(w * .78f, h * .12f),
        )
        drawCircle(
            brush = Brush.radialGradient(listOf(Color(0x1C397D91), Color.Transparent), center = Offset(w * .18f, h * .74f), radius = w * .36f),
            radius = w * .36f,
            center = Offset(w * .18f, h * .74f),
        )
        repeat(70) { i ->
            val x = ((i * 137.5f) % 100f) / 100f * w
            val y = ((i * 61.8f + (i % 7) * 9f) % 62f) / 100f * h
            drawCircle(Color.White.copy(alpha = if (i % 3 == 0) .28f else .14f), if (i % 5 == 0) 1.8f else 1.0f, Offset(x, y))
        }
    }
}

@Composable
private fun WideBoard(now: Long, lang: String, arabic: Boolean, h24: Boolean, mosque: String?, jumua: String?, today: List<Prayer>, list: List<Prayer>, nextIndex: Int, tomorrow: Boolean, target: Long?, next: Prayer?, hint: Boolean, weather: WeatherUi?, occasions: List<CountdownRow>, adjustment: Int, reminder: EveningMessage?) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        if (Settings.bool("showSunrise")) today.firstOrNull { it.id == "sunrise" }?.time?.let { InfoPill(Names.sunrise.get(lang), Fmt.time(it, h24, lang, arabic)) }
        Column(Modifier.weight(1f).padding(horizontal = 24.dp), horizontalAlignment = Alignment.End) {
            Text((mosque ?: "Mawaqit") + if (AppState.day?.stale == true) " · ${Names.stale.get(lang)}" else "", color = Gold, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(dateLine(now, lang, arabic), color = boardTextColor("mutedColor"), fontSize = Settings.int("dateSize").coerceIn(12, 40).sp)
            if (reminder != null) {
                Spacer(Modifier.height(6.dp))
                EveningReminderBanner(reminder, lang)
            } else if (occasions.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                OccasionStrip(occasions, now, lang, false)
            }
        }
        jumua?.let { InfoPill(Names.jumua.get(lang), Fmt.time(it, h24, lang, arabic)) }
    }
    Spacer(Modifier.height(24.dp))
    if (weather == null) {
        ClockBlock(now, lang, arabic, h24, false, adjustment = adjustment)
    } else {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cardWidth = (maxWidth * .30f).coerceIn(200.dp, 300.dp)
            val clockWidth = maxWidth - cardWidth - 16.dp
            val clockLimit = (clockWidth.value / if (h24) 5.3f else 6.7f).toInt().coerceIn(30, 190)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.weight(1f)) { ClockBlock(now, lang, arabic, h24, false, clockLimit, adjustment) }
                WeatherCard(weather, lang, arabic, now, Modifier.width(cardWidth))
            }
        }
    }
    Spacer(Modifier.height(Settings.int("headerGap").coerceIn(0, 80).dp))
    if (Settings.bool("showCountdown") && next != null && target != null) NextPanel(next, target, now, tomorrow, lang, arabic, h24, today, Modifier.width(760.dp))
    Spacer(Modifier.height(28.dp))
    PrayerTiles(list, nextIndex, tomorrow, lang, arabic, h24, false)
    if (hint) Text(Names.hint.get(lang), color = boardTextColor("mutedColor").copy(alpha = .55f), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun CompactBoard(now: Long, lang: String, arabic: Boolean, h24: Boolean, mosque: String?, jumua: String?, today: List<Prayer>, list: List<Prayer>, nextIndex: Int, tomorrow: Boolean, target: Long?, next: Prayer?, hint: Boolean, weather: WeatherUi?, occasions: List<CountdownRow>, adjustment: Int, reminder: EveningMessage?) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Text((mosque ?: "Mawaqit") + if (AppState.day?.stale == true) " · ${Names.stale.get(lang)}" else "", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(dateLine(now, lang, arabic), color = boardTextColor("mutedColor"), fontSize = Settings.int("dateSize").coerceIn(12, 28).sp, textAlign = TextAlign.Center)
        if (reminder != null) {
            Spacer(Modifier.height(8.dp))
            EveningReminderBanner(reminder, lang)
        }
        Spacer(Modifier.height(8.dp))
        ClockBlock(now, lang, arabic, h24, true, adjustment = adjustment)
        Spacer(Modifier.height(Settings.int("headerGap").coerceIn(0, 48).dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            if (Settings.bool("showSunrise")) today.firstOrNull { it.id == "sunrise" }?.time?.let { InfoPill(Names.sunrise.get(lang), Fmt.time(it, h24, lang, arabic)) }
            jumua?.let { InfoPill(Names.jumua.get(lang), Fmt.time(it, h24, lang, arabic)) }
        }
        Spacer(Modifier.height(14.dp))
        if (Settings.bool("showCountdown") && next != null && target != null) NextPanel(next, target, now, tomorrow, lang, arabic, h24, today, Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        PrayerTiles(list, nextIndex, tomorrow, lang, arabic, h24, true)
        if (occasions.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            OccasionStrip(occasions, now, lang, true)
        }
        weather?.let {
            Spacer(Modifier.height(16.dp))
            WeatherCard(it, lang, arabic, now, Modifier.widthIn(max = 400.dp).fillMaxWidth())
        }
        if (hint) Text(Names.hint.get(lang), color = boardTextColor("mutedColor").copy(alpha = .55f), fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun ClockBlock(now: Long, lang: String, arabic: Boolean, h24: Boolean, compact: Boolean, wideLimit: Int = 190, adjustment: Int = 0) {
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val minute = cal.get(Calendar.MINUTE)
    val second = if (Settings.bool("showSeconds")) String.format(Locale.US, ":%02d", cal.get(Calendar.SECOND)) else ""
    val clock = if (h24) Fmt.digits(String.format(Locale.US, "%02d:%02d%s", hour, minute, second), arabic) else {
        val h12 = if (hour % 12 == 0) 12 else hour % 12
        val suffix = if (hour < 12) (if (lang == "ar") "ص" else "AM") else (if (lang == "ar") "م" else "PM")
        Fmt.digits(String.format(Locale.US, "%d:%02d%s %s", h12, minute, second, suffix), arabic)
    }
    val size = if (compact) Settings.int("clockSize").coerceIn(30, 82) else Settings.int("clockSize").coerceIn(30, wideLimit)
    val clockWeight = when (Settings.str("fontWeight")) { "normal" -> FontWeight.Normal; "medium" -> FontWeight.Medium; else -> FontWeight.Bold }
    val horizontal = when (Settings.str("headerAlign")) { "start" -> Alignment.Start; "end" -> Alignment.End; else -> Alignment.CenterHorizontally }
    val textAlign = when (Settings.str("headerAlign")) { "start" -> TextAlign.Start; "end" -> TextAlign.End; else -> TextAlign.Center }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = horizontal) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(clock, color = boardTextColor("textColor"), fontSize = size.sp, fontWeight = clockWeight, maxLines = 1, softWrap = false, textAlign = textAlign, modifier = Modifier.fillMaxWidth())
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (Settings.bool("showHijri")) {
                Text(estimatedHijriLine(now, lang, arabic, adjustment), color = Gold, fontSize = if (compact) Settings.int("dateSize").coerceIn(12, 24).sp else Settings.int("dateSize").coerceIn(18, 40).sp, textAlign = textAlign)
            }
            Spacer(Modifier.width(12.dp))
            MoonBadge(now, lang)
        }
    }
}

private fun dateLine(now: Long, lang: String, arabic: Boolean) =
    Fmt.digits(SimpleDateFormat("EEEE d MMMM yyyy", Locale.forLanguageTag(lang)).format(Date(now)), arabic)

@Composable
private fun InfoPill(label: String, value: String) {
    val shape = RoundedCornerShape(Settings.int("corner").coerceIn(0, 48).dp)
    Column(Modifier.clip(shape).background(Glass).border(1.dp, Color.White.copy(alpha = .12f), shape).padding(horizontal = 16.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Gold.copy(alpha = .9f), fontSize = 15.sp)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(value, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun NextPanel(prayer: Prayer, target: Long, now: Long, tomorrow: Boolean, lang: String, arabic: Boolean, h24: Boolean, today: List<Prayer>, modifier: Modifier) {
    val secs = ((target - now) / 1000).coerceAtLeast(0)
    val previous = if (tomorrow) today.lastOrNull { it.id != "sunrise" } else today.takeWhile { it.id != prayer.id }.lastOrNull { it.id != "sunrise" }
    val start = previous?.let { runCatching { NextPrayer.atTime(now, it.time, 0) }.getOrNull() }
    val duration = if (start != null && target > start) (target - start).toFloat() else 0f
    val elapsed = if (duration > 0f) ((now - start!!).toFloat() / duration).coerceIn(0f, 1f) else 0f
    val ringValue = if (duration > 0f) 1f - elapsed else 1f
    val ringNumber = when {
        secs >= 3600 -> "${secs / 3600}:${String.format(Locale.US, "%02d", (secs / 60) % 60)}"
        secs >= 60 -> ceil(secs / 60.0).toInt().toString()
        else -> secs.toString()
    }
    val textWeight = when (Settings.str("fontWeight")) { "normal" -> FontWeight.Normal; "medium" -> FontWeight.Medium; else -> FontWeight.Bold }
    val ringUnit = when {
        secs >= 3600 -> Names.hour.get(lang)
        secs >= 60 -> Names.minute.get(lang)
        else -> Names.second.get(lang)
    }
    val shape = RoundedCornerShape(Settings.int("corner").coerceIn(0, 56).dp)
    Row(
        modifier.clip(shape).background(Color(0x55000000)).border(1.dp, Gold.copy(alpha = .55f), shape)
            .padding(horizontal = Settings.int("cardPad").coerceIn(0, 40).dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(Names.next.get(lang) + if (tomorrow) " · " + Names.tomorrow.get(lang) else "", color = boardTextColor("mutedColor"), fontSize = 16.sp)
            Text(Names.prayer[prayer.id]?.get(lang) ?: prayer.id, color = Gold, fontSize = Settings.int("nameSize").coerceIn(20, 48).sp, fontWeight = textWeight)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(Fmt.hms(secs, arabic), color = boardTextColor("textColor"), fontSize = Settings.int("countdownSize").coerceIn(12, 72).sp, fontWeight = textWeight, maxLines = 1)
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { elapsed },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp)),
                color = Gold,
                trackColor = Color.White.copy(alpha = .18f),
            )
            if (Settings.bool("showIqama") && prayer.iqama != null) {
                Text(Names.iqama.get(lang) + " " + Fmt.time(prayer.iqama, h24, lang, arabic), color = boardTextColor("mutedColor"), fontSize = Settings.int("iqamaSize").coerceIn(10, 30).sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        Spacer(Modifier.width(20.dp))
        Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { ringValue },
                modifier = Modifier.fillMaxSize(),
                color = Gold,
                trackColor = Color.White.copy(alpha = .16f),
                strokeWidth = 6.dp,
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(ringNumber, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Text(ringUnit, color = boardTextColor("mutedColor"), fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PrayerTiles(list: List<Prayer>, nextIndex: Int, tomorrow: Boolean, lang: String, arabic: Boolean, h24: Boolean, compact: Boolean) {
    val mode = Settings.str("layout")
    val columnMode = mode == "column"
    val gridMode = mode == "grid" || compact
    val rows = when {
        columnMode -> list.map { listOf(it) }
        gridMode -> list.chunked(3)
        else -> listOf(list)
    }
    val gap = Settings.int("cardGap").coerceIn(0, 32).dp
    val tileMode = when { columnMode -> "column"; gridMode -> "grid"; else -> "row" }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().then(if (tileMode == "row") Modifier.horizontalScroll(rememberScrollState()) else Modifier), horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { prayer ->
                    val index = list.indexOf(prayer)
                    val state = when {
                        tomorrow -> if (prayer.id == "fajr") TileState.NEXT else TileState.FUTURE
                        nextIndex < 0 -> TileState.FUTURE
                        index < nextIndex -> TileState.PAST
                        index == nextIndex -> TileState.NEXT
                        else -> TileState.FUTURE
                    }
                    PrayerTile(prayer, state, lang, arabic, h24, tileMode)
                }
                if (tileMode == "grid" && row.size < 3) repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun RowScope.PrayerTile(prayer: Prayer, state: TileState, lang: String, arabic: Boolean, h24: Boolean, tileMode: String) {
    val shape = RoundedCornerShape(Settings.int("corner").coerceIn(0, 56).dp)
    val forcedHeight = Settings.int("cardHeight").takeIf { it > 0 }?.dp
    val width = when (tileMode) { "column" -> Modifier.fillMaxWidth(); "grid" -> Modifier.weight(1f); else -> Modifier.width(240.dp) }
    val alpha = if (state == TileState.PAST) .75f else 1f
    val background = if (state == TileState.NEXT) Gold.copy(alpha = .19f) else Settings.color("cardColor").copy(alpha = Settings.int("cardOpacity").coerceIn(0, 100) / 100f)
    val nameColor = when (state) { TileState.PAST -> boardTextColor("passedColor"); TileState.NEXT -> Gold; TileState.FUTURE -> boardTextColor("accentColor") }
    val textWeight = when (Settings.str("fontWeight")) { "normal" -> FontWeight.Normal; "medium" -> FontWeight.Medium; else -> FontWeight.Bold }
    Column(width.then(if (forcedHeight != null) Modifier.height(forcedHeight) else Modifier).clip(shape).background(background)
        .border(if (state == TileState.NEXT) 2.dp else 1.dp, if (state == TileState.NEXT) Gold else Color.White.copy(alpha = .13f), shape)
        .padding(horizontal = Settings.int("cardPad").coerceIn(0, 40).dp, vertical = Settings.int("cardPad").coerceIn(0, 40).dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(Names.prayer[prayer.id]?.get(lang) ?: prayer.id, color = nameColor.copy(alpha = alpha), fontSize = Settings.int("nameSize").coerceIn(12, 48).sp, fontWeight = FontWeight.Bold, maxLines = 1)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(Fmt.time(prayer.time, h24, lang, arabic), color = boardTextColor("textColor").copy(alpha = alpha), fontSize = Settings.int("timeSize").coerceIn(14, 72).sp, fontWeight = textWeight, maxLines = 1, softWrap = false)
        }
        if (Settings.bool("showIqama") && prayer.iqama != null) Text(Names.iqama.get(lang) + " " + Fmt.time(prayer.iqama, h24, lang, arabic), color = boardTextColor("mutedColor").copy(alpha = .85f), fontSize = Settings.int("iqamaSize").coerceIn(10, 30).sp, maxLines = 1)
    }
}
