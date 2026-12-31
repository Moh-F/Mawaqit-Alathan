// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import android.content.pm.PackageManager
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import com.mohdev.alathan.BuildConfig
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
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
import java.util.Calendar
import java.util.Locale

private enum class TileState { PAST, NEXT, FUTURE }
private val Gold = Color(0xFFEACD90)
private val Glass = Color(0x960B1B25)
private val LocalMosqueHijriLine = staticCompositionLocalOf { "" }

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val isTelevision = remember(context) {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEVISION)
    }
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

    val weather = rememberWeather(lang)?.takeUnless { it.empty }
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
    // Keep clock and prayer geometry fixed; optional protection moves only the decorative field.
    val shift = if (Settings.bool("burnIn")) (((now / 60_000) % 5).toInt() - 2) * 2 else 0

    CompositionLocalProvider(LocalBoardPhoto provides (photo != null), LocalMosqueHijriLine provides mosqueHijriLine(now, lang, arabic, adjustment, day)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(brush)) {
            if (photo != null) BoardPhoto(photo, Modifier.fillMaxSize()) else StarField(Modifier.fillMaxSize().offset(x = shift.dp, y = shift.dp))
            val profile = BoardDisplayProfile.classify(maxWidth.value, maxHeight.value, isTelevision)
            val compact = profile.useScrollableBoard
            val photoSpace = if (photo != null) 28f else 0f
            val margin = BoardLayoutPolicy.margin(maxWidth.value, maxHeight.value - photoSpace, Settings.int("screenPad"), compact)
            val zoom = BoardLayoutPolicy.zoom(maxWidth.value - 2 * margin, maxHeight.value - photoSpace - 2 * margin, compact, Settings.int("boardScale"))
            val parentDensity = LocalDensity.current
            val boardDensity = remember(parentDensity, zoom) { Density(parentDensity.density * zoom, parentDensity.fontScale) }
            Column(
                Modifier.fillMaxSize().padding(bottom = photoSpace.dp)
                    .padding(horizontal = margin.dp, vertical = if (compact && maxWidth < 352.dp &&
                        Settings.str("layout") == "auto") minOf(margin, 8f).dp else margin.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (compact) CompactControls(lang, prayerStatus, hasDay = day != null, showSettings = !AppState.settingsOpen, tablet = profile.widthClass != BoardWidthClass.COMPACT)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                  CompositionLocalProvider(
                    LocalDensity provides boardDensity,
                    LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = boardFont(Settings.str("boardFont")), lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified),
                  ) {
                   Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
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
                            CompactBoard(now, lang, arabic, h24, day.mosque, day.jumua, allToday, list, next?.index ?: -1, next?.tomorrow == true, next?.targetMs, nextPrayer, hint, weather, occasions, adjustment, reminder, prayerStatus, profile)
                        } else {
                            Box(Modifier.fillMaxSize()) {
                                WideBoard(now, lang, arabic, h24, day.mosque, day.jumua, allToday, list, next?.index ?: -1, next?.tomorrow == true, next?.targetMs, nextPrayer, hint, weather, occasions, adjustment, reminder, prayerStatus)
                            }
                        }
                   }
                  }
                }
                if (compact && Settings.bool("showRibbon") && !AppState.settingsOpen) {
                    Box(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        VersionRibbon("v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", Modifier.align(Alignment.BottomEnd))
                    }
                }
            }
            photo?.takeIf { !AppState.settingsOpen }?.let { frame ->
                val creditMaxWidth = (maxWidth - 24.dp).coerceAtLeast(100.dp)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        contentAlignment = Alignment.CenterStart) {
                        PhotoCreditBar(frame.candidate.credit, lang, onClick = { photoDetails = frame.candidate.credit },
                            modifier = Modifier.widthIn(max = creditMaxWidth))
                    }
                }
            }
            if (!compact && !AppState.settingsOpen) {
                BoardSettingsButton(lang, Modifier.align(Alignment.TopEnd).padding(10.dp))
            }
        }
    }
    photoDetails?.let { credit -> PhotoCreditDialog(credit, lang) { photoDetails = null } }
}

@Composable
private fun BoardSettingsButton(lang: String, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val label = Tri("الإعدادات", "Settings", "Einstellungen").get(lang)
    IconButton(
        onClick = { AppState.settingsOpen = true },
        modifier = modifier.size(48.dp)
            .onFocusChanged { focused = it.hasFocus }
            .background(if (focused) Color(0xFF324B55) else Color.Transparent, shape)
            .border(if (focused) 3.dp else 0.dp, if (focused) Gold else Color.Transparent, shape)
            .semantics { contentDescription = label },
    ) {
        Text("⚙", color = Gold, fontSize = 24.sp)
    }
}

@Composable
private fun CompactControls(lang: String, status: PrayerTimesStatus, hasDay: Boolean, showSettings: Boolean, tablet: Boolean) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (hasDay && Settings.bool("showDeviceName")) {
            Text(android.os.Build.MODEL, color = boardTextColor("mutedColor"), fontSize = 14.sp, textAlign = TextAlign.Center)
        }
        if (hasDay && status == PrayerTimesStatus.SAVED) {
            TimesStatusBadge(savedTimesText(lang), warning = true)
        } else if (hasDay && status == PrayerTimesStatus.LOADED && Settings.bool("showTimesStatus")) {
            TimesStatusBadge(Names.timesOnline.get(lang), warning = false)
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(48.dp))
            Text(Names.appName.get(lang), color = Gold, fontSize = if (tablet) 28.sp else 22.sp,
                fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f))
            if (showSettings) BoardSettingsButton(lang) else Spacer(Modifier.width(48.dp))
        }
    }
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
    return Brush.verticalGradient(colors.map { androidx.compose.ui.graphics.lerp(it, Color(0xFF071923), .60f) })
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
private fun BoardHeader(mosque: String?, now: Long, lang: String, arabic: Boolean, compact: Boolean, defaultDateSize: Int) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // CompactControls owns the device/status/title and settings action outside the scrolling content.
        if (isDistinctMosqueName(mosque)) {
            Text(mosque.orEmpty(), color = boardTextColor("mutedColor"), fontSize = 14.sp, textAlign = TextAlign.Center)
        }
        val dateSize = BoardLayoutPolicy.adaptiveDefault(Settings.int("dateSize"), 32, defaultDateSize,
            compact && Settings.str("layout") == "auto")
        Text(dateLine(now, lang, arabic), color = boardTextColor("mutedColor"),
            fontSize = dateSize.coerceIn(12, if (compact) 32 else 90).sp, textAlign = TextAlign.Center)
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
private fun SunFridayRow(sunrise: String?, jumua: String?, lang: String, arabic: Boolean, h24: Boolean, markToday: Boolean = false) {
    if (sunrise == null && jumua == null) return
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val tablet = maxWidth >= 568.dp
        val inlineFacts = BoardLayoutPolicy.compactFacts(maxWidth.value, Settings.str("layout"), LocalDensity.current.fontScale, h24)
        Row(Modifier.widthIn(max = if (tablet) 540.dp else 400.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            sunrise?.let { InfoPill(if (markToday) Tri("شروق اليوم", "Sunrise today", "Sonnenaufgang heute").get(lang) else Names.sunrise.get(lang), Fmt.time(it, h24, lang, arabic), Modifier.weight(1f), tablet, inlineFacts) }
            jumua?.let { InfoPill(Names.jumua.get(lang), Fmt.time(it, h24, lang, arabic), Modifier.weight(1f), tablet, inlineFacts) }
        }
    }
}

private enum class ClockParts { ALL, TIME, CALENDAR }

/** Side zones on a TV, a non-overlapping stacked arrangement in narrow or zoomed windows. */
@Composable
private fun ClockWithPills(now: Long, lang: String, arabic: Boolean, h24: Boolean, compact: Boolean,
    adjustment: Int, sunrise: String?, jumua: String?, markToday: Boolean = false, shortPanel: Boolean = false, parts: ClockParts = ClockParts.ALL) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (!compact && maxWidth >= 620.dp && (sunrise != null || jumua != null)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                sunrise?.let { InfoPill(Names.sunrise.get(lang), Fmt.time(it, h24, lang, arabic), Modifier.width(150.dp)) }
                Box(Modifier.weight(1f)) { ClockBlock(now, lang, arabic, h24, compact, adjustment, parts = parts) }
                jumua?.let { InfoPill(Names.jumua.get(lang), Fmt.time(it, h24, lang, arabic), Modifier.width(150.dp)) }
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ClockBlock(now, lang, arabic, h24, compact, adjustment, shortPanel, parts)
                SunFridayRow(sunrise, jumua, lang, arabic, h24, markToday)
            }
        }
    }
}

@Composable
private fun WideBoard(now: Long, lang: String, arabic: Boolean, h24: Boolean, mosque: String?, jumua: String?, today: List<Prayer>, list: List<Prayer>, nextIndex: Int, tomorrow: Boolean, target: Long?, next: Prayer?, hint: Boolean, weather: WeatherUi?, occasions: List<CountdownRow>, adjustment: Int, reminder: EveningMessage?, prayerStatus: PrayerTimesStatus) {
    val accent = boardTextColor("accentColor")
    val ink = boardTextColor("textColor")
    val muted = boardTextColor("mutedColor")
    val surface = if (ink.luminance() > .5f) Color(0x9C06141C) else Color(0xBFFFFFFF)
    val sunrise = today.firstOrNull { it.id == "sunrise" }?.time.takeIf { Settings.bool("showSunrise") }
    val shape = RoundedCornerShape(Settings.int("corner").coerceIn(8, 32).dp)
    val statusText = when {
        prayerStatus == PrayerTimesStatus.SAVED -> savedTimesText(lang)
        prayerStatus == PrayerTimesStatus.LOADED && Settings.bool("showTimesStatus") -> Names.timesOnline.get(lang)
        else -> ""
    }
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val shownHour = if (h24) hour else (hour + 11) % 12 + 1
    val clock = Fmt.digits(String.format(Locale.US, "%02d:%02d", shownHour, cal.get(Calendar.MINUTE)), arabic)
    val seconds = Fmt.digits(String.format(Locale.US, ":%02d", cal.get(Calendar.SECOND)), arabic)
    val suffix = if (h24) "" else if (hour < 12) (if (lang == "ar") "ص" else "AM") else (if (lang == "ar") "م" else "PM")
    val clockTail = (if (Settings.bool("showSeconds")) seconds else "") + if (suffix.isBlank()) "" else " $suffix"
    val showNext = Settings.bool("showCountdown") && next != null && target != null
    val visible = list.withIndex().filter { it.value.id != "sunrise" || BoardLayoutPolicy.sunriseTileVisible(Settings.str("sunrisePosition"), tomorrow) }
    // One finite vertical budget; reserve space for all prayer cards without a scroll.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = (Settings.int("cardGap") * .65f).coerceIn(3f, (maxHeight.value * .025f).coerceAtLeast(3f)).dp
        val compactGap = (Settings.int("cardPad") * .22f).coerceIn(2f, (maxHeight.value * .014f).coerceAtLeast(2f)).dp
        val scale = Settings.int("boardScale").coerceIn(60,160) / 100f
        val titleSize = (maxHeight.value * .047f * scale).toInt().coerceIn(12, 38)
        val labelSize = (maxHeight.value * .031f * scale).toInt().coerceIn(11, 25)
        val dateSize = Settings.int("dateSize").coerceIn(12, 70)
        val clockSize = minOf(Settings.int("clockSize"), (maxHeight.value * .27f).toInt().coerceAtLeast(30))
        val columns = BoardLayoutPolicy.tvColumns(visible.size, Settings.str("layout"))
        val rowCount = ((visible.size + columns - 1) / columns).coerceAtLeast(1)
        // Keep the original proportional layout at the default settings.
        val sunHeader = Settings.str("sunrisePosition") == "header" && (sunrise != null || jumua != null)
        val lowerWeather = weather != null && Settings.str("weatherPosition") == "bottom"
        val clockAlign = when (Settings.str("headerAlign")) {
            "start" -> if (lang == "ar") TextAlign.Right else TextAlign.Left
            "end" -> if (lang == "ar") TextAlign.Left else TextAlign.Right
            else -> TextAlign.Center
        }
        val requestedGap = Settings.int("headerGap")
        val afterClock = if (requestedGap == 24) gap else
            (if (requestedGap < 24) gap.value * requestedGap / 24f
             else gap.value + (requestedGap - 24)).coerceIn(0f, maxHeight.value * .08f).dp
        val requestedHeight = Settings.int("cardHeight")
        val cardsModifier = Modifier.fillMaxWidth()
        val cardsHeight = (requestedHeight.toFloat() * rowCount + compactGap.value * (rowCount - 1))
            .coerceIn(maxHeight.value * (if (rowCount > 2) .36f else if (rowCount == 2) .25f else .15f),
                maxHeight.value * (if (rowCount > 2) .52f else .38f)).dp
        Column(Modifier.fillMaxSize()) {
            // Brand in the reading-direction corner, device + connection exactly centered.
            val warning = prayerStatus == PrayerTimesStatus.SAVED
            val showDevice = Settings.bool("showDeviceName")
            val topOccasions = BoardLayoutPolicy.occasionsAtTop(Settings.str("occasionPosition"), false)
            Column(Modifier.fillMaxWidth().weight(.12f)) {
                Row(Modifier.fillMaxWidth().weight(if (warning) .59f else 1f),
                    horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        FitBoardText(Names.appName.get(lang), accent, labelSize + 5, FontWeight.Bold,
                            textAlign = TextAlign.Start, modifier = Modifier.weight(.57f).fillMaxWidth())
                        if (isDistinctMosqueName(mosque)) {
                            FitBoardText(mosque.orEmpty(), ink, labelSize, textAlign = TextAlign.Start, modifier = Modifier.weight(.43f).fillMaxWidth())
                        } else Spacer(Modifier.weight(.43f))
                    }
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (showDevice) {
                            FitBoardText(android.os.Build.MODEL, muted, labelSize,
                                modifier = Modifier.weight(if (!warning && statusText.isNotEmpty()) .54f else 1f).fillMaxWidth())
                        }
                        if (!warning && statusText.isNotEmpty()) {
                            FitBoardText(statusText, Color(0xFF81E3B0), labelSize, FontWeight.Bold,
                                modifier = Modifier.weight(if (showDevice) .46f else 1f).fillMaxWidth())
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        if (Settings.bool("showRibbon")) FitBoardText("v${BuildConfig.VERSION_NAME} · ${BuildConfig.VERSION_CODE}", muted,
                            (labelSize * .78f).toInt(), textAlign = TextAlign.End, modifier = Modifier.weight(.57f).fillMaxWidth())
                        else Spacer(Modifier.weight(.57f))
                        Spacer(Modifier.weight(.43f))
                    }
                }
                // A saved-day warning must remain readable, not squeezed into a narrow status column.
                if (warning) {
                    FitBoardText(statusText, Color(0xFFFFB4AB), labelSize, FontWeight.Medium,
                        modifier = Modifier.weight(.41f).fillMaxWidth()
                            .background(Color(0xD8291411), shape).padding(horizontal = gap))
                }
            }
            Spacer(Modifier.height(gap))
            if (topOccasions && (occasions.isNotEmpty() || reminder != null)) {
                TvOccasionsRow(occasions, reminder, now, lang, labelSize, titleSize, gap, Modifier.fillMaxWidth().weight(.11f))
                Spacer(Modifier.height(gap))
            }

            if (sunHeader) {
                Row(Modifier.fillMaxWidth().weight(.095f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    sunrise?.let { TvValueCard(Names.sunrise.get(lang), Fmt.time(it, h24, lang, arabic), labelSize, titleSize, Modifier.weight(1f).fillMaxHeight(), ink) }
                    jumua?.let { TvValueCard(Names.jumua.get(lang), Fmt.time(it, h24, lang, arabic), labelSize, titleSize, Modifier.weight(1f).fillMaxHeight(), ink) }
                }
                Spacer(Modifier.height(gap))
            }
            // Physically fixed side zones even under Arabic RTL. The clock is one LTR text run.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth().weight(if (rowCount > 2) .31f else .52f),
                    horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(.24f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        if (weather != null && !lowerWeather) {
                            CompositionLocalProvider(LocalLayoutDirection provides if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                                TvWeatherCard(weather, lang, arabic, now, labelSize, titleSize, surface, Modifier.fillMaxSize())
                            }
                        }
                    }
                    Column(Modifier.weight(.52f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(compactGap)) {
                        if (Settings.bool("showClock")) {
                            FitBoardText(clock, ink, clockSize, FontWeight.Bold, FontFamily.Monospace,
                                modifier = Modifier.weight(if (showNext) .46f else .62f).fillMaxWidth(), smallTail = clockTail, textAlign = clockAlign)
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                            FitBoardText(dateLine(now, lang, arabic), ink.copy(alpha = .88f), dateSize,
                                modifier = Modifier.weight(.14f).fillMaxWidth())
                            if (Settings.bool("showHijri") || Settings.bool("showMoon")) {
                                val moon = moonState(now)
                                val glyph = listOf("🌑","🌒","🌓","🌔","🌕","🌖","🌗","🌘")[moon.phaseIndex]
                                val moonText = if (Settings.bool("showMoon")) "$glyph ${Fmt.digits("${(moon.illumination * 100).toInt()}%", arabic)}" else ""
                                val hijri = if (Settings.bool("showHijri")) LocalMosqueHijriLine.current else ""
                                FitBoardText(listOf(hijri, moonText).filter { it.isNotBlank() }.joinToString("  ·  "), accent, dateSize,
                                    moonGlyph = glyph.takeIf { moonText.isNotEmpty() },
                                    modifier = Modifier.weight(.14f).fillMaxWidth())
                            }
                            if (showNext && next != null && target != null) {
                                Row(Modifier.fillMaxWidth(.90f).weight(.26f).background(surface, shape)
                                    .border(1.dp, accent.copy(alpha = .55f), shape).padding(horizontal = gap, vertical = compactGap),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
                                    val nextLabel = Names.next.get(lang) + " · " + (Names.prayer[next.id]?.get(lang) ?: next.id) +
                                        if (tomorrow) " · " + Names.tomorrow.get(lang) else ""
                                    FitBoardText(nextLabel, accent, labelSize + 1, FontWeight.Bold, modifier = Modifier.weight(1f).fillMaxHeight())
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        FitBoardText(Fmt.hms(((target - now + 999L) / 1000L).coerceAtLeast(0L), arabic), ink,
                                            Settings.int("countdownSize"), FontWeight.Bold, FontFamily.Monospace,
                                            modifier = Modifier.weight(1.15f).fillMaxHeight())
                                    }
                                }
                            }
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr) {
                        Column(Modifier.weight(.24f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Spacer(Modifier.weight(.15f))
                            if (!sunHeader && sunrise != null && Settings.str("sunrisePosition") != "cards") {
                                TvValueCard(Names.sunrise.get(lang), Fmt.time(sunrise, h24, lang, arabic), labelSize, titleSize + 4,
                                    Modifier.weight(.35f).fillMaxWidth(.82f), ink)
                            }
                            if (!sunHeader && jumua != null) TvValueCard(Names.jumua.get(lang), Fmt.time(jumua, h24, lang, arabic), labelSize, titleSize + 4,
                                Modifier.weight(.35f).fillMaxWidth(.82f), ink)
                            Spacer(Modifier.weight(.15f))
                        }
                    }
                }
            }

            if (visible.isNotEmpty()) {
                Spacer(Modifier.height(afterClock))
                val cards = if (requestedHeight > 0) cardsModifier.height(cardsHeight)
                    else cardsModifier.weight(if (rowCount > 2) .46f else .25f)
                Column(cards, verticalArrangement = Arrangement.spacedBy(compactGap)) {
                    visible.chunked(columns).forEach { group ->
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            group.forEach { (index, prayer) ->
                                val isNext = index == nextIndex
                                val past = !tomorrow && nextIndex >= 0 && index < nextIndex
                                val cardBg = if (isNext) accent.copy(alpha = .15f) else Settings.color("cardColor").copy(alpha = (Settings.int("cardOpacity") / 100f).coerceIn(0f, .28f))
                                Column(Modifier.weight(1f).fillMaxHeight().clip(shape).background(surface).background(cardBg)
                                    .border(if (isNext) 2.dp else 1.dp, if (isNext) accent else muted.copy(alpha = .22f), shape)
                                    .padding(horizontal = gap, vertical = compactGap),
                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                    val label = Names.prayer[prayer.id]?.get(lang) ?: prayer.id
                                    FitBoardText(label, if (isNext) accent else if (past) ink.copy(alpha = .80f) else accent.copy(alpha = .90f),
                                        Settings.int("nameSize"), FontWeight.Bold, modifier = Modifier.weight(.30f).fillMaxWidth())
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        FitBoardText(Fmt.time(prayer.time, h24, lang, arabic), ink, Settings.int("timeSize"),
                                            FontWeight.Bold, numberFont(), modifier = Modifier.weight(.48f).fillMaxWidth())
                                    }
                                    if (Settings.bool("showIqama")) FitBoardText(prayer.iqama?.let {
                                        Names.iqama.get(lang) + " " + Fmt.time(it, h24, lang, arabic)
                                    } ?: " ", ink.copy(alpha = .78f), Settings.int("iqamaSize"), modifier = Modifier.weight(.22f).fillMaxWidth())
                                }
                            }
                            repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            if (lowerWeather && weather != null) {
                Spacer(Modifier.height(gap))
                TvWeatherStrip(weather, lang, arabic, now, labelSize, surface, Modifier.fillMaxWidth().weight(.17f))
            }
            if (!topOccasions && (occasions.isNotEmpty() || reminder != null)) {
                Spacer(Modifier.height(gap))
                TvOccasionsRow(occasions, reminder, now, lang, labelSize, titleSize, gap, Modifier.fillMaxWidth().weight(.11f))
            }
        }
    }
}

@Composable
private fun TvOccasionsRow(occasions: List<CountdownRow>, reminder: EveningMessage?, now: Long, lang: String,
    labelSize: Int, titleSize: Int, gap: androidx.compose.ui.unit.Dp, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(gap)) {
        val count = minOf(3, occasions.size)
        repeat(count) { i ->
            val row = occasions[((now / 12_000L).toInt() % occasions.size + i) % occasions.size]
            TvValueCard(row.label + if (row.estimated) " ≈" else "", row.value, labelSize,
                titleSize, Modifier.weight(1f).fillMaxHeight())
        }
        reminder?.let {
            TvValueCard(Tri("تذكير", "Reminder", "Erinnerung").get(lang), it.title + if (it.estimated) " ≈" else "",
                labelSize, labelSize + 4, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun TvValueCard(label: String, value: String, labelSize: Int, valueSize: Int, modifier: Modifier, valueColor: Color? = null) {
    val shape = RoundedCornerShape(Settings.int("corner").coerceIn(8, 32).dp)
    val surface = if (boardTextColor("textColor").luminance() > .5f) Glass else Color(0xBFFFFFFF)
    Column(modifier.clip(shape).background(surface).border(1.dp, boardTextColor("mutedColor").copy(alpha = .20f), shape)
        .padding(horizontal = 8.dp, vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        FitBoardText(label, boardTextColor("mutedColor"), labelSize, modifier = Modifier.weight(.4f).fillMaxWidth())
        FitBoardText(value, valueColor ?: boardTextColor("accentColor"), valueSize, FontWeight.Bold, modifier = Modifier.weight(.6f).fillMaxWidth())
    }
}

@Composable
private fun CompactBoard(now: Long, lang: String, arabic: Boolean, h24: Boolean, mosque: String?, jumua: String?, today: List<Prayer>, list: List<Prayer>, nextIndex: Int, tomorrow: Boolean, target: Long?, next: Prayer?, hint: Boolean, weather: WeatherUi?, occasions: List<CountdownRow>, adjustment: Int, reminder: EveningMessage?, prayerStatus: PrayerTimesStatus, profile: BoardDisplayProfile) {
    val position = Settings.str("sunrisePosition")
    val sunrise = today.firstOrNull { it.id == "sunrise" }?.time.takeIf { Settings.bool("showSunrise") }
    val topOccasions = BoardLayoutPolicy.occasionsAtTop(Settings.str("occasionPosition"), true)
    val weatherWithClock = weather != null && Settings.str("weatherPosition") == "clock"
    BoxWithConstraints(Modifier.fillMaxSize()) {
      val viewportHeight = maxHeight
      val spaciousPortrait = !profile.isLandscape && profile.widthClass != BoardWidthClass.COMPACT && Settings.str("layout") == "auto"
      val prayersFirst = BoardLayoutPolicy.prayersFirst(profile, viewportHeight.value, Settings.str("layout"))
      val denseDefaults = BoardLayoutPolicy.useDenseDefaults(profile, viewportHeight.value, Settings.str("layout"), Settings.int("boardScale"), LocalDensity.current.fontScale)
      val split = BoardLayoutPolicy.splitBoard(profile, maxWidth.value, Settings.str("layout"), LocalDensity.current.fontScale)
      val headerClock = BoardLayoutPolicy.headerClock(profile, Settings.str("layout"))
      val phoneTimer = denseDefaults && profile.widthClass == BoardWidthClass.COMPACT && !split
      val smallWeather = headerClock && phoneTimer && weatherWithClock && maxWidth < 320.dp
      val tabletPair = !split && weatherWithClock && maxWidth >= 560.dp && !profile.isLandscape &&
          Settings.str("layout") == "auto" && LocalDensity.current.fontScale <= 1.15f
      val eventColumns = if (split || (spaciousPortrait && maxWidth >= 540.dp))
          BoardLayoutPolicy.eventColumns(maxWidth.value, LocalDensity.current.fontScale) else 1
      val defaultDateSize = if (spaciousPortrait && maxWidth >= 720.dp) 24 else if (eventColumns > 1) 20 else 18
      val shortTablet = spaciousPortrait && denseDefaults && eventColumns > 1
      val clockPanel: @Composable () -> Unit = {
          ClockWithPills(now, lang, arabic, h24, true, adjustment, sunrise.takeIf { position == "clock" }, jumua.takeIf { position == "clock" }, tomorrow, shortPanel = split || phoneTimer,
              parts = if (headerClock) ClockParts.CALENDAR else ClockParts.ALL)
      }
      val weatherPanel: @Composable () -> Unit = {
          if (weather != null) WeatherCard(weather, lang, arabic, now,
              Modifier.widthIn(max = 400.dp).fillMaxWidth(), collapsible = denseDefaults && (split || maxWidth < 360.dp), summary = smallWeather || (split && denseDefaults && viewportHeight < 480.dp), largeText = tabletPair || split)
      }
      Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = if (spaciousPortrait) viewportHeight else 0.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = if (spaciousPortrait) Arrangement.SpaceEvenly else Arrangement.Top) {
        BoardHeader(mosque, now, lang, arabic, true, defaultDateSize)
        if (headerClock) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (Settings.bool("showClock")) {
                    Box(Modifier.widthIn(max = if (Settings.int("clockSize") == 180) 480.dp else androidx.compose.ui.unit.Dp.Infinity).fillMaxWidth()) {
                        ClockBlock(now, lang, arabic, h24, true, adjustment, phoneTimer, ClockParts.TIME)
                    }
                }
                if (phoneTimer && Settings.bool("showCountdown") && next != null && target != null) {
                    NextPanel(next, target, now, tomorrow, lang, arabic, h24, today, Modifier.fillMaxWidth(), denseDefaults, inlineTimer = true)
                }
            }
        }
        if (split) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1.25f), horizontalAlignment = Alignment.CenterHorizontally) {
                    PrayerTiles(list, nextIndex, tomorrow, lang, arabic, h24, true, profile, denseDefaults, shortPanel = true)
                    if (Settings.bool("showCountdown") && next != null && target != null) {
                        Spacer(Modifier.height(8.dp))
                        NextPanel(next, target, now, tomorrow, lang, arabic, h24, today, Modifier.fillMaxWidth(), denseDefaults, inlineTimer = true)
                    }
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    clockPanel()
                    if (weatherWithClock) {
                        Spacer(Modifier.height(8.dp))
                        weatherPanel()
                    }
                }
            }
        } else if (prayersFirst) {
            Spacer(Modifier.height(6.dp))
            PrayerTiles(list, nextIndex, tomorrow, lang, arabic, h24, true, profile, denseDefaults)
            if (!smallWeather) Spacer(Modifier.height(8.dp))
        }
        if (position != "clock") SunFridayRow(sunrise.takeIf { position == "header" }, jumua, lang, arabic, h24, tomorrow)
        if (reminder != null) {
            Spacer(Modifier.height(8.dp))
            EveningReminderBanner(reminder, lang)
        }
        if (topOccasions && occasions.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            OccasionStrip(occasions, now, lang, true, tablet = profile.widthClass != BoardWidthClass.COMPACT, columns = eventColumns)
        }
        if (!split) {
            Spacer(Modifier.height(8.dp))
            if (tabletPair) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { clockPanel() }
                    Box(Modifier.weight(1f)) { weatherPanel() }
                }
            } else {
                clockPanel()
                if (!headerClock && phoneTimer && Settings.bool("showCountdown") && next != null && target != null) {
                    Spacer(Modifier.height(6.dp))
                    NextPanel(next, target, now, tomorrow, lang, arabic, h24, today, Modifier.fillMaxWidth(), denseDefaults, inlineTimer = true)
                }
                if (weatherWithClock) {
                    Spacer(Modifier.height(8.dp))
                    weatherPanel()
                }
            }
        }
        if (!split || Settings.int("headerGap") != 24) Spacer(Modifier.height(BoardLayoutPolicy.adaptiveDefault(Settings.int("headerGap"), 24, 10, denseDefaults).coerceIn(0, 80).dp))
        if (!split && !phoneTimer && Settings.bool("showCountdown") && next != null && target != null) {
            NextPanel(next, target, now, tomorrow, lang, arabic, h24, today, Modifier.fillMaxWidth(), denseDefaults, inlineTimer = shortTablet)
            Spacer(Modifier.height(if (denseDefaults) 8.dp else 16.dp))
        }
        if (!split && !prayersFirst) PrayerTiles(list, nextIndex, tomorrow, lang, arabic, h24, true, profile, denseDefaults)
        if (!topOccasions && occasions.isNotEmpty()) {
            Spacer(Modifier.height(if (split || shortTablet) 4.dp else 16.dp))
            OccasionStrip(occasions, now, lang, true, tablet = profile.widthClass != BoardWidthClass.COMPACT, columns = eventColumns)
        }
        if (!weatherWithClock && weather != null) {
            Spacer(Modifier.height(16.dp))
            weatherPanel()
        }
        if (hint) Text(Names.hint.get(lang), color = boardTextColor("mutedColor").copy(alpha = .55f), fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
      }
    }
}

@Composable
private fun ClockBlock(now: Long, lang: String, arabic: Boolean, h24: Boolean, compact: Boolean, adjustment: Int, shortPanel: Boolean = false, parts: ClockParts = ClockParts.ALL) {
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val minute = cal.get(Calendar.MINUTE)
    val second = if (Settings.bool("showSeconds")) String.format(Locale.US, ":%02d", cal.get(Calendar.SECOND)) else ""
    val shownHour = if (h24) hour else (hour + 11) % 12 + 1
    val clock = Fmt.digits(String.format(Locale.US, "%02d:%02d", shownHour, minute), arabic)
    val suffix = if (h24) "" else if (hour < 12) (if (lang == "ar") "ص" else "AM") else (if (lang == "ar") "م" else "PM")
    val clockTail = Fmt.digits(second + if (suffix.isBlank()) "" else " $suffix", arabic)
    val size = Settings.int("clockSize").coerceIn(30, if (compact) 150 else 320)
    val clockWeight = when (Settings.str("fontWeight")) { "normal" -> FontWeight.Normal; "medium" -> FontWeight.Medium; else -> FontWeight.Bold }
    val horizontal = when (Settings.str("headerAlign")) { "start" -> Alignment.Start; "end" -> Alignment.End; else -> Alignment.CenterHorizontally }
    val textAlign = when (Settings.str("headerAlign")) { "start" -> TextAlign.Start; "end" -> TextAlign.End; else -> TextAlign.Center }
    val showHijri = parts != ClockParts.TIME && Settings.bool("showHijri")
    val showMoon = parts != ClockParts.TIME && Settings.bool("showMoon")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = horizontal) {
        if (parts != ClockParts.CALENDAR && Settings.bool("showClock")) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val preferred = if (compact && Settings.int("clockSize") == 180 && Settings.str("layout") == "auto")
                        BoardLayoutPolicy.automaticClockSize(maxWidth.value, if (shortPanel) minOf(56, size) else size) else size
                    FitBoardText(clock, boardTextColor("textColor"), preferred, clockWeight, FontFamily.Monospace, textAlign, smallTail = clockTail)
                }
            }
        }
        if (showHijri || showMoon) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val date = LocalMosqueHijriLine.current
                val dateSize = BoardLayoutPolicy.adaptiveDefault(Settings.int("dateSize"), 32, 20, shortPanel).coerceIn(12, if (compact) 32 else 90)
                if (showHijri && showMoon && ((!shortPanel && (compact || maxWidth < 500.dp)) || Settings.int("moonScale") > 160)) {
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
    BoardDatePolicy.gregorian(now, lang, arabic, Settings.str("gregorianDateFormat"))

private fun isDistinctMosqueName(mosque: String?): Boolean = !mosque.isNullOrBlank() &&
    listOf("Mawaqit Alathan", "Mawaqit", "مواقيت الأذان").none { mosque.equals(it, ignoreCase = true) }

@Composable
private fun InfoPill(label: String, value: String, modifier: Modifier = Modifier, tablet: Boolean = false, inlineFacts: Boolean = false) {
    val shape = RoundedCornerShape(Settings.int("corner").coerceIn(0, 48).dp)
    if (inlineFacts) {
        Row(modifier.clip(shape).background(Glass).border(1.dp, Gold.copy(alpha = .3f), shape)
            .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.weight(1f)) { FitBoardText(label, Gold, 14, FontWeight.Medium) }
            Box(Modifier.weight(1f)) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    FitBoardText(value, Color.White, 19, FontWeight.Bold, numberFont())
                }
            }
        }
        return
    }
    Column(modifier.clip(shape).background(Glass).border(1.dp, Color.White.copy(alpha = .12f), shape).padding(horizontal = 10.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        FitBoardText(label, Gold.copy(alpha = .9f), if (tablet) 18 else 15)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            FitBoardText(value, Color.White, if (tablet) 40 else 32, FontWeight.Bold, numberFont())
        }
    }
}

@Composable
private fun NextPanel(prayer: Prayer, target: Long, now: Long, tomorrow: Boolean, lang: String, arabic: Boolean, h24: Boolean, today: List<Prayer>, modifier: Modifier, denseDefaults: Boolean = false, inlineTimer: Boolean = false) {
    val secs = ((target - now) / 1000).coerceAtLeast(0)
    val previous = if (tomorrow) today.lastOrNull { it.id != "sunrise" } else today.takeWhile { it.id != prayer.id }.lastOrNull { it.id != "sunrise" }
    val start = previous?.let { runCatching { NextPrayer.atTime(now, it.time, 0) }.getOrNull() }
    val duration = if (start != null && target > start) (target - start).toFloat() else 0f
    val elapsed = if (duration > 0f) ((now - start!!).toFloat() / duration).coerceIn(0f, 1f) else 0f
    val textWeight = when (Settings.str("fontWeight")) { "normal" -> FontWeight.Normal; "medium" -> FontWeight.Medium; else -> FontWeight.Bold }
    val shape = RoundedCornerShape(Settings.int("corner").coerceIn(0, 80).dp)
    BoxWithConstraints(modifier.clip(shape).background(Color(0x55000000)).border(1.dp, Gold.copy(alpha = .55f), shape)) {
        val pad = (maxWidth.value * .06f).coerceAtMost(BoardLayoutPolicy.adaptiveDefault(Settings.int("cardPad"), 20, 12, denseDefaults).toFloat()).dp
        val content: @Composable (Modifier) -> Unit = { contentModifier ->
            Column(contentModifier, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Names.next.get(lang) + if (tomorrow) " · " + Names.tomorrow.get(lang) else "",
                    color = boardTextColor("mutedColor"), fontSize = 16.sp, textAlign = TextAlign.Center)
                FitBoardText(Names.prayer[prayer.id]?.get(lang) ?: prayer.id, Gold, BoardLayoutPolicy.adaptiveDefault(Settings.int("nameSize"), 34, 27, denseDefaults), textWeight)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    FitBoardText(Fmt.hms(secs, arabic), boardTextColor("textColor"), BoardLayoutPolicy.adaptiveDefault(Settings.int("countdownSize"), 48, 40, denseDefaults), textWeight, numberFont())
                }
                Spacer(Modifier.height(if (denseDefaults) 4.dp else 8.dp))
                LinearProgressIndicator(
                    progress = { elapsed },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp)),
                    color = Gold,
                    trackColor = Color.White.copy(alpha = .18f),
                )
                if (Settings.bool("showIqama") && prayer.iqama != null) {
                    FitBoardText(Names.iqama.get(lang) + " " + Fmt.time(prayer.iqama, h24, lang, arabic),
                        boardTextColor("mutedColor"), BoardLayoutPolicy.adaptiveDefault(Settings.int("iqamaSize"), 20, 18, denseDefaults), modifier = Modifier.padding(top = if (denseDefaults) 3.dp else 6.dp))
                }
            }
        }
        if (inlineTimer) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        val label = Names.prayer[prayer.id]?.get(lang) ?: prayer.id
                        FitBoardText(label + if (tomorrow) " · " + Names.tomorrow.get(lang) else "",
                            Gold, 18, FontWeight.Bold)
                    }
                    Box(Modifier.weight(1.25f)) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            FitBoardText(Fmt.hms(secs, arabic), boardTextColor("textColor"),
                                BoardLayoutPolicy.adaptiveDefault(Settings.int("countdownSize"), 48, 26, denseDefaults),
                                textWeight, numberFont())
                        }
                    }
                }
                LinearProgressIndicator(progress = { elapsed }, color = Gold,
                    trackColor = Color.White.copy(alpha = .18f),
                    modifier = Modifier.fillMaxWidth().height(3.dp))
            }
        } else content(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = if (denseDefaults) 7.dp else 12.dp))
    }
}

@Composable
private fun PrayerTiles(list: List<Prayer>, nextIndex: Int, tomorrow: Boolean, lang: String, arabic: Boolean, h24: Boolean, compact: Boolean, profile: BoardDisplayProfile, denseDefaults: Boolean = false, shortPanel: Boolean = false) {
    // Keep indexes from the original verified rows; placement never changes prayer or next-prayer calculations.
    val visible = list.withIndex().filter { it.value.id != "sunrise" || BoardLayoutPolicy.sunriseTileVisible(Settings.str("sunrisePosition"), tomorrow) }
    if (visible.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val availableWidth = maxWidth.value
        val tight = (shortPanel && denseDefaults) || BoardLayoutPolicy.tightTiles(availableWidth, denseDefaults)
        val gap = BoardLayoutPolicy.gap(BoardLayoutPolicy.adaptiveDefault(Settings.int("cardGap"), 16, if (tight) 6 else 10, denseDefaults), availableWidth)
        val layout = Settings.str("layout")
        val columns = BoardLayoutPolicy.columns(availableWidth, visible.size, layout, compact, gap, LocalDensity.current.fontScale, profile.autoMaxColumns)
        val automatic = layout == "auto"
        val rows = if (automatic) {
            var offset = 0
            BoardLayoutPolicy.balancedRowSizes(visible.size, columns).map { size ->
                visible.subList(offset, offset + size).also { offset += size }
            }
        } else visible.chunked(columns)
        val reserveIqama = Settings.bool("showIqama") && visible.any { it.value.iqama != null }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap.dp)) {
            if (tomorrow) Text(Tri("مواقيت الغد", "Tomorrow’s times", "Gebetszeiten morgen").get(lang),
                color = Gold, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            rows.forEach { row ->
                val rowColumns = if (automatic) row.size else columns
                val tileWidth = BoardLayoutPolicy.tileWidth(availableWidth, rowColumns, gap)
                val padding = BoardLayoutPolicy.tilePadding(tileWidth, BoardLayoutPolicy.adaptiveDefault(Settings.int("cardPad"), 20, if (tight) 6 else 12, denseDefaults)).dp
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap.dp)) {
                    row.forEach { (index, prayer) ->
                        val state = when {
                            tomorrow -> if (prayer.id == "fajr") TileState.NEXT else TileState.FUTURE
                            nextIndex < 0 -> TileState.FUTURE
                            index < nextIndex -> TileState.PAST
                            index == nextIndex -> TileState.NEXT
                            else -> TileState.FUTURE
                        }
                        val minHeight = if (Settings.int("cardHeight") > 0) Settings.int("cardHeight").toFloat()
                            else BoardLayoutPolicy.automaticTileMinHeight(profile, automatic, rows.size, tileWidth)
                        PrayerTile(prayer, state, lang, arabic, h24, padding, reserveIqama, minHeight.dp, denseDefaults, tight)
                    }
                    repeat(rowColumns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun RowScope.PrayerTile(prayer: Prayer, state: TileState, lang: String, arabic: Boolean, h24: Boolean, padding: androidx.compose.ui.unit.Dp, reserveIqama: Boolean, minHeight: androidx.compose.ui.unit.Dp, denseDefaults: Boolean, tight: Boolean) {
    val shape = RoundedCornerShape(Settings.int("corner").dp)
    val alpha = if (state == TileState.PAST) .94f else 1f
    val background = if (state == TileState.NEXT) Gold.copy(alpha = .27f) else Settings.color("cardColor").copy(alpha = Settings.int("cardOpacity").coerceIn(0, 100) / 100f)
    val nameColor = when (state) { TileState.PAST -> if (Settings.color("passedColor") == Color(0xFF879FA9)) androidx.compose.ui.graphics.lerp(boardTextColor("passedColor"), boardTextColor("textColor"), .28f) else boardTextColor("passedColor"); TileState.NEXT -> Gold; TileState.FUTURE -> boardTextColor("accentColor") }
    val textWeight = when (Settings.str("fontWeight")) { "normal" -> FontWeight.Normal; "medium" -> FontWeight.Medium; else -> FontWeight.Bold }
    Column(Modifier.weight(1f).heightIn(min = minHeight).clip(shape).background(background)
        .border(if (state == TileState.NEXT) 2.dp else 1.dp, if (state == TileState.NEXT) Gold else Color.White.copy(alpha = .13f), shape)
        .padding(padding), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        FitBoardText(Names.prayer[prayer.id]?.get(lang) ?: prayer.id, nameColor.copy(alpha = alpha), BoardLayoutPolicy.adaptiveDefault(Settings.int("nameSize"), 34, if (tight) 23 else 30, denseDefaults), FontWeight.Bold)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            FitBoardText(Fmt.time(prayer.time, h24, lang, arabic), boardTextColor("textColor").copy(alpha = alpha),
                BoardLayoutPolicy.adaptiveDefault(Settings.int("timeSize"), 56, if (tight) 36 else 48, denseDefaults), textWeight, numberFont())
        }
        if (reserveIqama) FitBoardText(
            prayer.iqama?.let { Names.iqama.get(lang) + " " + Fmt.time(it, h24, lang, arabic) } ?: " ",
            boardTextColor("mutedColor"), BoardLayoutPolicy.adaptiveDefault(Settings.int("iqamaSize"), 20, if (tight) 16 else 18, denseDefaults))
    }
}
