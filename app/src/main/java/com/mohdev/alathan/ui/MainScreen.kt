// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohdev.alathan.core.Fmt
import com.mohdev.alathan.core.Settings
import com.mohdev.alathan.core.Tri
import com.mohdev.alathan.data.DatedPrayerRows
import com.mohdev.alathan.data.NextPrayer
import com.mohdev.alathan.data.PersonalOccasions
import com.mohdev.alathan.data.PhotoCredit
import com.mohdev.alathan.data.Prayer
import com.mohdev.alathan.data.PrayerStatusPolicy
import com.mohdev.alathan.data.PrayerTimesStatus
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
    val prayerStatus = PrayerStatusPolicy.classify(day != null, day?.stale ?: true, day?.fetchedAt ?: 0L, now, AppState.networkAvailable)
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
            val photoSpace = if (photo != null) 36f else 0f
            val margin = BoardLayoutPolicy.margin(maxWidth.value, maxHeight.value - photoSpace, Settings.int("screenPad"), compact)
            val zoom = BoardLayoutPolicy.zoom(maxWidth.value - 2 * margin, maxHeight.value - photoSpace - 2 * margin, compact, Settings.int("boardScale"))
            val parentDensity = LocalDensity.current
            val boardDensity = remember(parentDensity, zoom) { Density(parentDensity.density * zoom, parentDensity.fontScale) }
            Column(
                Modifier.fillMaxSize().padding(bottom = photoSpace.dp)
                    .padding(margin.dp).offset(x = shift.dp, y = shift.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              CompositionLocalProvider(
                LocalDensity provides boardDensity,
                LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = boardFont(Settings.str("boardFont")), lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified),
              ) {
                if (day == null) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (AppState.networkAvailable == false || AppState.lastAttemptMosque == mosqueUrl && AppState.prayerFailure != null) {
                            TimesStatusBadge(prayerStatusText(lang, mosqueUrl), warning = true)
                        } else {
                            Text(prayerStatusText(lang, mosqueUrl), color = boardTextColor("mutedColor"), fontSize = 24.sp, textAlign = TextAlign.Center)
                        }
                    }
                    if (occasions.isNotEmpty()) OccasionStrip(occasions, now, lang, false, Modifier.widthIn(max = 580.dp).padding(bottom = 8.dp))
                    weather?.let { WeatherCard(it, lang, arabic, now, Modifier.widthIn(max = 340.dp).fillMaxWidth()) }
                } else if (compact) {
                    CompactBoard(now, lang, arabic, h24, day.mosque, day.jumua, allToday, list, next?.index ?: -1, next?.tomorrow == true, next?.targetMs, nextPrayer, hint, weather, occasions, adjustment, reminder, prayerStatus)
                } else {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                        WideBoard(now, lang, arabic, h24, day.mosque, day.jumua, allToday, list, next?.index ?: -1, next?.tomorrow == true, next?.targetMs, nextPrayer, hint, weather, occasions, adjustment, reminder, prayerStatus)
                    }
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
private fun MoonBadge(now: Long, lang: String, compact: Boolean) {
    val moon = remember(now / 60_000L) { moonState(now) }
    val glyph = listOf("🌑", "🌒", "🌓", "🌔", "🌕", "🌖", "🌗", "🌘")[moon.phaseIndex]
    val label = listOf(Names.moonNew, Names.moonWaxingCrescent, Names.moonFirstQuarter, Names.moonWaxingGibbous, Names.moonFull, Names.moonWaningGibbous, Names.moonLastQuarter, Names.moonWaningCrescent)[moon.phaseIndex].get(lang)
    val scale = Settings.int("moonScale").coerceIn(40, 250) / 100f
    val diameter = (38f * scale).coerceAtMost(if (compact) 70f else 95f)
    val glow = Settings.int("moonGlow").coerceIn(0, 100) / 100f
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(diameter.dp), contentAlignment = Alignment.Center) {
            if (glow > 0) Canvas(Modifier.fillMaxSize()) {
                drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = glow * .32f), Color.Transparent)))
            }
            CircularProgressIndicator(
                progress = { moon.illumination },
                modifier = Modifier.fillMaxSize(),
                color = Gold,
                trackColor = Color.White.copy(alpha = .14f),
                strokeWidth = (2f * scale).coerceIn(1f, 4f).dp,
            )
            Text(glyph, fontSize = (diameter * .55f).sp)
        }
        Column {
            Text(label, color = boardTextColor("mutedColor"), fontSize = 12.sp)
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
private fun BoardHeader(mosque: String?, status: PrayerTimesStatus, now: Long, lang: String, arabic: Boolean, compact: Boolean) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(mosque ?: "Mawaqit", color = Gold,
            fontSize = (if (compact) 22 else 28).sp, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center)
        Text(dateLine(now, lang, arabic), color = boardTextColor("mutedColor"),
            fontSize = Settings.int("dateSize").coerceIn(12, if (compact) 28 else 90).sp, textAlign = TextAlign.Center)
        if (status == PrayerTimesStatus.SAVED) {
            TimesStatusBadge(savedTimesText(lang), warning = true)
        } else if (status == PrayerTimesStatus.LOADED && Settings.bool("showTimesStatus")) {
            TimesStatusBadge(Names.timesOnline.get(lang), warning = false)
        }
        if (Settings.bool("showDeviceName")) {
            Text(android.os.Build.MODEL, color = boardTextColor("mutedColor"), fontSize = 14.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun TimesStatusBadge(message: String, warning: Boolean) {
    val tint = if (warning) Color(0xFFFFB4AB) else Color(0xFF8EE6B0)
    val background = if (warning) Color(0xEB291411) else Color(0xE611251C)
    Text(message, color = tint,
        modifier = Modifier.widthIn(max = 740.dp).padding(horizontal = 4.dp, vertical = 3.dp)
            .background(background, RoundedCornerShape(8.dp))
            .border(1.dp, tint.copy(alpha = .45f), RoundedCornerShape(8.dp))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
}

@Composable
private fun SunFridayRow(sunrise: String?, jumua: String?, lang: String, arabic: Boolean, h24: Boolean) {
    if (sunrise == null && jumua == null) return
    Row(Modifier.widthIn(max = 400.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        sunrise?.let { InfoPill(Names.sunrise.get(lang), Fmt.time(it, h24, lang, arabic), Modifier.weight(1f)) }
        jumua?.let { InfoPill(Names.jumua.get(lang), Fmt.time(it, h24, lang, arabic), Modifier.weight(1f)) }
    }
}

/** Side zones on a TV, a non-overlapping stacked arrangement in narrow or zoomed windows. */
@Composable
private fun ClockWithPills(now: Long, lang: String, arabic: Boolean, h24: Boolean, compact: Boolean,
    adjustment: Int, sunrise: String?, jumua: String?) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (!compact && maxWidth >= 620.dp && (sunrise != null || jumua != null)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                sunrise?.let { InfoPill(Names.sunrise.get(lang), Fmt.time(it, h24, lang, arabic), Modifier.width(150.dp)) }
                Box(Modifier.weight(1f)) { ClockBlock(now, lang, arabic, h24, compact, adjustment) }
                jumua?.let { InfoPill(Names.jumua.get(lang), Fmt.time(it, h24, lang, arabic), Modifier.width(150.dp)) }
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ClockBlock(now, lang, arabic, h24, compact, adjustment)
                SunFridayRow(sunrise, jumua, lang, arabic, h24)
            }
        }
    }
}

@Composable
private fun WideBoard(now: Long, lang: String, arabic: Boolean, h24: Boolean, mosque: String?, jumua: String?, today: List<Prayer>, list: List<Prayer>, nextIndex: Int, tomorrow: Boolean, target: Long?, next: Prayer?, hint: Boolean, weather: WeatherUi?, occasions: List<CountdownRow>, adjustment: Int, reminder: EveningMessage?, prayerStatus: PrayerTimesStatus) {
    val position = Settings.str("sunrisePosition")
    val sunrise = today.firstOrNull { it.id == "sunrise" }?.time.takeIf { Settings.bool("showSunrise") }
    val topOccasions = BoardLayoutPolicy.occasionsAtTop(Settings.str("occasionPosition"), false)
    val weatherWithClock = weather != null && Settings.str("weatherPosition") == "clock"
    BoardHeader(mosque, prayerStatus, now, lang, arabic, false)
    if (position != "clock") SunFridayRow(sunrise.takeIf { position == "header" }, jumua, lang, arabic, h24)
    if (reminder != null) {
        Spacer(Modifier.height(6.dp))
        EveningReminderBanner(reminder, lang)
    }
    if (topOccasions && occasions.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        OccasionStrip(occasions, now, lang, false)
    }
    Spacer(Modifier.height(16.dp))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val sideSun = sunrise.takeIf { position == "clock" }
        val sideFri = jumua.takeIf { position == "clock" }
        if (weatherWithClock && weather != null && maxWidth >= 960.dp) {
            val cardWidth = (maxWidth * .25f).coerceIn(220.dp, 300.dp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.weight(1f)) { ClockWithPills(now, lang, arabic, h24, false, adjustment, sideSun, sideFri) }
                WeatherCard(weather, lang, arabic, now, Modifier.width(cardWidth))
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ClockWithPills(now, lang, arabic, h24, false, adjustment, sideSun, sideFri)
                if (weatherWithClock && weather != null) {
                    Spacer(Modifier.height(8.dp))
                    WeatherCard(weather, lang, arabic, now, Modifier.widthIn(max = 400.dp).fillMaxWidth())
                }
            }
        }
    }
    Spacer(Modifier.height(Settings.int("headerGap").dp))
    if (Settings.bool("showCountdown") && next != null && target != null) {
        NextPanel(next, target, now, tomorrow, lang, arabic, h24, today, Modifier.widthIn(max = 760.dp).fillMaxWidth())
        Spacer(Modifier.height(20.dp))
    }
    PrayerTiles(list, nextIndex, tomorrow, lang, arabic, h24, false)
    if (!topOccasions && occasions.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        OccasionStrip(occasions, now, lang, false)
    }
    if (!weatherWithClock && weather != null) {
        Spacer(Modifier.height(12.dp))
        WeatherCard(weather, lang, arabic, now, Modifier.widthIn(max = 400.dp).fillMaxWidth())
    }
    if (hint) Text(Names.hint.get(lang), color = boardTextColor("mutedColor").copy(alpha = .55f), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun CompactBoard(now: Long, lang: String, arabic: Boolean, h24: Boolean, mosque: String?, jumua: String?, today: List<Prayer>, list: List<Prayer>, nextIndex: Int, tomorrow: Boolean, target: Long?, next: Prayer?, hint: Boolean, weather: WeatherUi?, occasions: List<CountdownRow>, adjustment: Int, reminder: EveningMessage?, prayerStatus: PrayerTimesStatus) {
    val position = Settings.str("sunrisePosition")
    val sunrise = today.firstOrNull { it.id == "sunrise" }?.time.takeIf { Settings.bool("showSunrise") }
    val topOccasions = BoardLayoutPolicy.occasionsAtTop(Settings.str("occasionPosition"), true)
    val weatherWithClock = weather != null && Settings.str("weatherPosition") == "clock"
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        BoardHeader(mosque, prayerStatus, now, lang, arabic, true)
        if (position != "clock") SunFridayRow(sunrise.takeIf { position == "header" }, jumua, lang, arabic, h24)
        if (reminder != null) {
            Spacer(Modifier.height(8.dp))
            EveningReminderBanner(reminder, lang)
        }
        if (topOccasions && occasions.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            OccasionStrip(occasions, now, lang, true)
        }
        Spacer(Modifier.height(8.dp))
        ClockWithPills(now, lang, arabic, h24, true, adjustment, sunrise.takeIf { position == "clock" }, jumua.takeIf { position == "clock" })
        if (weatherWithClock && weather != null) {
            Spacer(Modifier.height(12.dp))
            WeatherCard(weather, lang, arabic, now, Modifier.widthIn(max = 400.dp).fillMaxWidth())
        }
        Spacer(Modifier.height(Settings.int("headerGap").coerceIn(0, 80).dp))
        if (Settings.bool("showCountdown") && next != null && target != null) {
            NextPanel(next, target, now, tomorrow, lang, arabic, h24, today, Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
        }
        PrayerTiles(list, nextIndex, tomorrow, lang, arabic, h24, true)
        if (!topOccasions && occasions.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            OccasionStrip(occasions, now, lang, true)
        }
        if (!weatherWithClock && weather != null) {
            Spacer(Modifier.height(16.dp))
            WeatherCard(weather, lang, arabic, now, Modifier.widthIn(max = 400.dp).fillMaxWidth())
        }
        if (hint) Text(Names.hint.get(lang), color = boardTextColor("mutedColor").copy(alpha = .55f), fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun ClockBlock(now: Long, lang: String, arabic: Boolean, h24: Boolean, compact: Boolean, adjustment: Int) {
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val minute = cal.get(Calendar.MINUTE)
    val second = if (Settings.bool("showSeconds")) String.format(Locale.US, ":%02d", cal.get(Calendar.SECOND)) else ""
    val clock = if (h24) Fmt.digits(String.format(Locale.US, "%02d:%02d%s", hour, minute, second), arabic) else {
        val h12 = if (hour % 12 == 0) 12 else hour % 12
        val suffix = if (hour < 12) (if (lang == "ar") "ص" else "AM") else (if (lang == "ar") "م" else "PM")
        Fmt.digits(String.format(Locale.US, "%d:%02d%s %s", h12, minute, second, suffix), arabic)
    }
    val size = Settings.int("clockSize").coerceIn(30, if (compact) 120 else 320)
    val clockWeight = when (Settings.str("fontWeight")) { "normal" -> FontWeight.Normal; "medium" -> FontWeight.Medium; else -> FontWeight.Bold }
    val horizontal = when (Settings.str("headerAlign")) { "start" -> Alignment.Start; "end" -> Alignment.End; else -> Alignment.CenterHorizontally }
    val textAlign = when (Settings.str("headerAlign")) { "start" -> TextAlign.Start; "end" -> TextAlign.End; else -> TextAlign.Center }
    val showHijri = Settings.bool("showHijri")
    val showMoon = Settings.bool("showMoon")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = horizontal) {
        if (Settings.bool("showClock")) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                FitBoardText(clock, boardTextColor("textColor"), size, clockWeight, numberFont(), textAlign)
            }
        }
        if (showHijri || showMoon) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val date = estimatedHijriLine(now, lang, arabic, adjustment)
                val dateSize = Settings.int("dateSize").coerceIn(12, if (compact) 32 else 90)
                if (showHijri && showMoon && (compact || maxWidth < 500.dp || Settings.int("moonScale") > 160)) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(date, color = Gold, fontSize = dateSize.sp, textAlign = TextAlign.Center)
                        MoonBadge(now, lang, compact)
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                        if (showHijri) Text(date, color = Gold, fontSize = dateSize.sp, textAlign = TextAlign.Center,
                            modifier = if (showMoon) Modifier.weight(1f, fill = false) else Modifier)
                        if (showMoon) MoonBadge(now, lang, compact)
                    }
                }
            }
        }
    }
}

private fun dateLine(now: Long, lang: String, arabic: Boolean) =
    Fmt.digits(SimpleDateFormat("EEEE d MMMM yyyy", Locale.forLanguageTag(lang)).format(Date(now)), arabic)

@Composable
private fun InfoPill(label: String, value: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Settings.int("corner").coerceIn(0, 48).dp)
    Column(modifier.clip(shape).background(Glass).border(1.dp, Color.White.copy(alpha = .12f), shape).padding(horizontal = 10.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        FitBoardText(label, Gold.copy(alpha = .9f), 15)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            FitBoardText(value, Color.White, 32, FontWeight.Bold, numberFont())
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
    val shape = RoundedCornerShape(Settings.int("corner").coerceIn(0, 80).dp)
    BoxWithConstraints(modifier.clip(shape).background(Color(0x55000000)).border(1.dp, Gold.copy(alpha = .55f), shape)) {
        val pad = (maxWidth.value * .06f).coerceAtMost(Settings.int("cardPad").toFloat()).dp
        val content: @Composable (Modifier) -> Unit = { contentModifier ->
            Column(contentModifier, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Names.next.get(lang) + if (tomorrow) " · " + Names.tomorrow.get(lang) else "",
                    color = boardTextColor("mutedColor"), fontSize = 16.sp, textAlign = TextAlign.Center)
                FitBoardText(Names.prayer[prayer.id]?.get(lang) ?: prayer.id, Gold, Settings.int("nameSize"), textWeight)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    FitBoardText(Fmt.hms(secs, arabic), boardTextColor("textColor"), Settings.int("countdownSize"), textWeight, numberFont())
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { elapsed },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp)),
                    color = Gold,
                    trackColor = Color.White.copy(alpha = .18f),
                )
                if (Settings.bool("showIqama") && prayer.iqama != null) {
                    FitBoardText(Names.iqama.get(lang) + " " + Fmt.time(prayer.iqama, h24, lang, arabic),
                        boardTextColor("mutedColor"), Settings.int("iqamaSize"), modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        val ring: @Composable () -> Unit = {
            Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(progress = { ringValue }, modifier = Modifier.fillMaxSize(), color = Gold,
                    trackColor = Color.White.copy(alpha = .16f), strokeWidth = 6.dp)
                Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        FitBoardText(Fmt.digits(ringNumber, arabic), Color.White, 20, FontWeight.Bold, numberFont())
                    }
                    FitBoardText(ringUnit, boardTextColor("mutedColor"), 11)
                }
            }
        }
        if (maxWidth >= 350.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                content(Modifier.weight(1f))
                ring()
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content(Modifier.fillMaxWidth())
                ring()
            }
        }
    }
}

@Composable
private fun PrayerTiles(list: List<Prayer>, nextIndex: Int, tomorrow: Boolean, lang: String, arabic: Boolean, h24: Boolean, compact: Boolean) {
    // Keep indexes from the original verified rows; placement never changes prayer or next-prayer calculations.
    val visible = list.withIndex().filter { it.value.id != "sunrise" || BoardLayoutPolicy.sunriseTileVisible(Settings.str("sunrisePosition"), tomorrow) }
    if (visible.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = BoardLayoutPolicy.gap(Settings.int("cardGap"), maxWidth.value)
        val columns = BoardLayoutPolicy.columns(maxWidth.value, visible.size, Settings.str("layout"), compact, gap, LocalDensity.current.fontScale)
        val tileWidth = BoardLayoutPolicy.tileWidth(maxWidth.value, columns, gap)
        val padding = BoardLayoutPolicy.tilePadding(tileWidth, Settings.int("cardPad")).dp
        val reserveIqama = Settings.bool("showIqama") && visible.any { it.value.iqama != null }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap.dp)) {
            visible.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap.dp)) {
                    row.forEach { (index, prayer) ->
                        val state = when {
                            tomorrow -> if (prayer.id == "fajr") TileState.NEXT else TileState.FUTURE
                            nextIndex < 0 -> TileState.FUTURE
                            index < nextIndex -> TileState.PAST
                            index == nextIndex -> TileState.NEXT
                            else -> TileState.FUTURE
                        }
                        PrayerTile(prayer, state, lang, arabic, h24, padding, reserveIqama)
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun RowScope.PrayerTile(prayer: Prayer, state: TileState, lang: String, arabic: Boolean, h24: Boolean, padding: androidx.compose.ui.unit.Dp, reserveIqama: Boolean) {
    val shape = RoundedCornerShape(Settings.int("corner").dp)
    val minHeight = Settings.int("cardHeight").dp
    val alpha = if (state == TileState.PAST) .75f else 1f
    val background = if (state == TileState.NEXT) Gold.copy(alpha = .19f) else Settings.color("cardColor").copy(alpha = Settings.int("cardOpacity").coerceIn(0, 100) / 100f)
    val nameColor = when (state) { TileState.PAST -> boardTextColor("passedColor"); TileState.NEXT -> Gold; TileState.FUTURE -> boardTextColor("accentColor") }
    val textWeight = when (Settings.str("fontWeight")) { "normal" -> FontWeight.Normal; "medium" -> FontWeight.Medium; else -> FontWeight.Bold }
    Column(Modifier.weight(1f).heightIn(min = minHeight).clip(shape).background(background)
        .border(if (state == TileState.NEXT) 2.dp else 1.dp, if (state == TileState.NEXT) Gold else Color.White.copy(alpha = .13f), shape)
        .padding(padding), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        FitBoardText(Names.prayer[prayer.id]?.get(lang) ?: prayer.id, nameColor.copy(alpha = alpha), Settings.int("nameSize"), FontWeight.Bold)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            FitBoardText(Fmt.time(prayer.time, h24, lang, arabic), boardTextColor("textColor").copy(alpha = alpha),
                Settings.int("timeSize"), textWeight, numberFont())
        }
        if (reserveIqama) FitBoardText(
            prayer.iqama?.let { Names.iqama.get(lang) + " " + Fmt.time(it, h24, lang, arabic) } ?: " ",
            boardTextColor("mutedColor").copy(alpha = .85f), Settings.int("iqamaSize"))
    }
}
