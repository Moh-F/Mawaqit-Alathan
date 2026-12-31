// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.foundation.clickable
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
import com.mohdev.alathan.data.WeatherCache
import com.mohdev.alathan.data.WeatherData
import com.mohdev.alathan.data.WeatherFailure
import com.mohdev.alathan.data.WeatherLocation
import com.mohdev.alathan.data.WeatherLocationException
import com.mohdev.alathan.data.WeatherRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.mohdev.alathan.data.WeatherDay
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt

internal data class WeatherUi(val data: WeatherData? = null, val failure: WeatherFailure? = null, val empty: Boolean = false)

/** Weather is opt-in. Changing or disabling the location immediately discards old city data. */
@Composable
internal fun rememberWeather(lang: String): WeatherUi? {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val enabled = Settings.bool("showWeather")
    val place = Settings.str("weatherLocation").trim()
    val settingsOpen = AppState.settingsOpen
    var state by remember(enabled, place, lang) { mutableStateOf(WeatherUi(empty = place.isEmpty())) }
    var location by remember(enabled, place, lang) { mutableStateOf<WeatherLocation?>(null) }
    LaunchedEffect(enabled, place, lang, settingsOpen) {
        if (!enabled || place.isBlank()) {
            WeatherCache.access(context, "", lang)
            return@LaunchedEffect
        }
        if (state.data == null) {
            WeatherCache.access(context, place, lang)?.let {
                state = WeatherUi(data = it, failure = WeatherFailure.UNAVAILABLE)
            }
        }
        if (settingsOpen) return@LaunchedEffect
        // LAN edits may arrive in quick succession; only the settled value should be queried.
        delay(1000)
        while (true) {
            try {
                val resolved = location ?: WeatherRepository.resolve(place, lang).also { location = it }
                val fresh = WeatherRepository.snapshot(resolved)
                state = WeatherUi(data = fresh.first)
                WeatherCache.access(context, place, lang, fresh)
            } catch (e: CancellationException) {
                throw e
            } catch (e: WeatherLocationException) {
                state = WeatherUi(failure = e.failure)
            } catch (_: Exception) {
                val cached = state.data?.takeIf {
                    System.currentTimeMillis() - it.fetchedAt in 0..WeatherRepository.MAX_STALE_MS
                }
                state = WeatherUi(data = cached, failure = WeatherFailure.UNAVAILABLE)
            }
            delay(if (state.failure == WeatherFailure.UNAVAILABLE) 60_000L else WeatherRepository.REFRESH_MS)
        }
    }
    return if (enabled) state else null
}

private fun conditions(code: Int, isDay: Boolean): Pair<String, Tri> = when (code) {
    0 -> (if (isDay) "☀" else "☾") to Tri("صافٍ", "Clear", "Klar")
    1, 2 -> "⛅" to Tri("غائم جزئياً", "Partly cloudy", "Teilweise bewölkt")
    3 -> "☁" to Tri("غائم", "Cloudy", "Bewölkt")
    45, 48 -> "≋" to Tri("ضباب", "Fog", "Nebel")
    51, 53, 55, 56, 57 -> "☔" to Tri("رذاذ", "Drizzle", "Nieselregen")
    61, 63, 65, 66, 67, 80, 81, 82 -> "☔" to Tri("مطر", "Rain", "Regen")
    71, 73, 75, 77, 85, 86 -> "❄" to Tri("ثلوج", "Snow", "Schnee")
    95, 96, 99 -> "ϟ" to Tri("عاصفة رعدية", "Thunderstorm", "Gewitter")
    else -> "—" to Tri("غير معروف", "Unknown", "Unbekannt")
}

private fun weatherZone(data: WeatherData): TimeZone =
    data.zoneId?.let { TimeZone.getTimeZone(it) } ?: TimeZone.getDefault()

private fun weatherDays(data: WeatherData, now: Long): List<WeatherDay> =
    data.days.filter { it.date >= BoardDatePolicy.dayKey(now, weatherZone(data)) }.take(3)

private fun updatedWeatherText(data: WeatherData, state: WeatherUi, lang: String, arabic: Boolean, now: Long): Pair<String, Boolean> {
    // Update was observed by this device, so use the same local clock format as the board.
    val fetched = SimpleDateFormat("HH:mm", Locale.US).format(Date(data.fetchedAt))
    val time = Fmt.time(fetched, Settings.bool("hour24"), lang, arabic)
    val stale = state.failure != null || now - data.fetchedAt > WeatherRepository.REFRESH_MS + 30_000L
    val label = Tri("آخر تحديث", "Last update", "Zuletzt aktualisiert").get(lang)
    val suffix = if (stale) " · " + Tri("محفوظ", "Saved", "Gespeichert").get(lang) else ""
    return "$label $time$suffix" to stale
}

@Composable
internal fun WeatherCard(state: WeatherUi, lang: String, arabic: Boolean, now: Long, modifier: Modifier = Modifier, collapsible: Boolean = false, summary: Boolean = false, largeText: Boolean = false) {
    val shape = RoundedCornerShape(Settings.int("corner").coerceIn(0, 40).dp)
    val faint = Color.White.copy(alpha = .88f)
    val gold = Color(0xFFF4C95D)
    fun digits(s: String) = Fmt.digits(s, arabic)
    fun tri(ar: String, en: String, de: String) = Tri(ar, en, de).get(lang)
    val data = state.data?.takeIf { now - it.fetchedAt in -60_000L..WeatherRepository.MAX_STALE_MS }
    Column(
        modifier.background(Color(0x66070D18), shape).border(1.dp, Color.White.copy(alpha = .12f), shape)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (data == null) {
            val message = when {
                state.empty -> tri("حدّد موقع الطقس في الإعدادات", "Set weather location in settings", "Wetterort in Einstellungen festlegen")
                state.failure == WeatherFailure.AMBIGUOUS -> tri("عدة مدن متطابقة؛ استخدم بحث واختيار المدينة", "Multiple matching cities; choose a city in Settings", "Mehrere passende Orte; Ort in Einstellungen auswählen")
                state.failure == WeatherFailure.NOT_FOUND -> tri("لم يتطابق الاسم؛ استخدم البحث في الإعدادات", "Name did not match; use city search in Settings", "Name stimmt nicht überein; Ortssuche in Einstellungen nutzen")
                state.failure == WeatherFailure.INVALID -> tri("تحقّق من صيغة الموقع", "Check location format", "Ortsformat prüfen")
                state.failure != null || state.data != null -> tri("الطقس غير متاح", "Weather unavailable", "Wetter nicht verfügbar")
                else -> tri("جاري جلب الطقس…", "Loading weather…", "Wetter wird geladen…")
            }
            Text(message, textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = faint, fontSize = (if (largeText) 17 else 13).sp)
        } else {
            val (icon, description) = conditions(data.code, data.isDay)
            var expanded by remember(collapsible, summary) { mutableStateOf(false) }
            if (summary && !expanded) {
                val (stamp, stale) = updatedWeatherText(data, state, lang, arabic, now)
                Column(Modifier.fillMaxWidth().clickable { expanded = true },
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$icon  " + digits("${data.temperature.roundToInt()}°C") + "  ·  " +
                        tri("تفاصيل الطقس", "Weather details", "Wetterdetails"),
                        color = gold, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(stamp, color = if (stale) gold else faint, fontSize = (if (largeText) 14 else 11).sp)
                }
                Text("Open-Meteo · GeoNames", color = faint, fontSize = 10.sp)
                return@Column
            }
            Text(data.location.label, color = gold, fontSize = (if (largeText) 17 else 13).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(icon, color = gold, fontSize = 23.sp)
                Text(digits("${data.temperature.roundToInt()}°C"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (if (largeText) 30 else 24).sp)
                Text(description.get(lang), textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = faint, fontSize = (if (largeText) 16 else 12).sp, maxLines = 2)
            }
            if (collapsible) {
                Text(if (expanded) tri("إخفاء التفاصيل", "Hide details", "Weniger anzeigen")
                    else tri("تفاصيل الطقس", "Weather details", "Wetterdetails"),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = gold, fontSize = (if (largeText) 17 else 13).sp,
                    modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 6.dp))
            }
            if (!collapsible || expanded) {
                Text(digits("${tri("المحسوسة", "Feels", "Gefühlt")} ${data.feelsLike.roundToInt()}° · ${tri("الرطوبة", "Humidity", "Feuchte")} ${data.humidity}%"),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = faint, fontSize = (if (largeText) 16 else 12).sp)
                Text(digits("${tri("الرياح", "Wind", "Wind")} ${data.wind.roundToInt()} ${tri("كم/س", "km/h", "km/h")}"), textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = faint, fontSize = (if (largeText) 16 else 12).sp)
                Row(Modifier.widthIn(max = if (largeText) 304.dp else 264.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    weatherDays(data, now).forEach { day ->
                        val (dayIcon, _) = conditions(day.code, true)
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(BoardDatePolicy.forecastLabel(day.date, now, lang, arabic, weatherZone(data)), textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = faint, fontSize = (if (largeText) 16 else 12).sp, fontWeight = FontWeight.Medium)
                            Text(dayIcon, color = gold, fontSize = 16.sp)
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(digits("↑${day.high.roundToInt()}° ↓${day.low.roundToInt()}°"), color = Color.White, fontSize = (if (largeText) 14 else 11).sp, maxLines = 1)
                            }
                            day.rain?.let { Text(digits("☔ $it%"), textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = faint, fontSize = (if (largeText) 14 else 11).sp, maxLines = 1) }
                        }
                    }
                }
            }
            val (updated, stale) = updatedWeatherText(data, state, lang, arabic, now)
            Text(updated, textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = if (stale) gold else faint, fontSize = (if (largeText) 14 else 11).sp)
        }
        Text("Open-Meteo · GeoNames", textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = faint, fontSize = 10.sp)
    }
}

/** Bounded, TV-distance forecast card; preserves weather details without stealing the clock's width. */
@Composable
internal fun TvWeatherCard(state: WeatherUi, lang: String, arabic: Boolean, now: Long, labelSize: Int,
    titleSize: Int, surface: Color, modifier: Modifier = Modifier) {
    val ink = boardTextColor("textColor")
    val muted = boardTextColor("mutedColor")
    val accent = boardTextColor("accentColor")
    val shape = RoundedCornerShape(Settings.int("corner").coerceIn(8, 32).dp)
    val data = state.data?.takeIf { now - it.fetchedAt in -60_000L..WeatherRepository.MAX_STALE_MS }
    fun tr(ar: String, en: String, de: String) = Tri(ar, en, de).get(lang)
    fun digits(value: String) = Fmt.digits(value, arabic)
    Column(modifier.background(surface, shape).border(1.dp, muted.copy(alpha = .23f), shape)
        .padding(9.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (data == null) {
            FitBoardText(tr("الطقس", "Weather", "Wetter"), accent, labelSize, FontWeight.Bold, modifier = Modifier.weight(.25f).fillMaxWidth())
            FitBoardText(when {
                state.empty -> tr("حدّد المدينة", "Set location", "Ort auswählen")
                state.failure != null -> tr("الطقس غير متاح", "Weather unavailable", "Wetter nicht verfügbar")
                else -> tr("جارٍ تحميل الطقس", "Loading weather", "Wetter wird geladen")
            }, ink, labelSize, modifier = Modifier.weight(.55f).fillMaxWidth())
        } else {
            val (icon, description) = conditions(data.code, data.isDay)
            FitBoardText(data.location.label, accent, labelSize + 1, FontWeight.Bold, modifier = Modifier.weight(.11f).fillMaxWidth())
            FitBoardText(digits("$icon  ${data.temperature.roundToInt()}°C"), ink, titleSize + 13, FontWeight.Bold,
                modifier = Modifier.weight(.21f).fillMaxWidth())
            FitBoardText(description.get(lang), muted, labelSize, modifier = Modifier.weight(.08f).fillMaxWidth())
            FitBoardText(digits("${tr("المحسوسة", "Feels", "Gefühlt")} ${data.feelsLike.roundToInt()}° · ${tr("الرطوبة", "Humidity", "Feuchte")} ${data.humidity}%"),
                ink, labelSize, modifier = Modifier.weight(.10f).fillMaxWidth())
            FitBoardText(digits("${tr("الرياح", "Wind", "Wind")} ${data.wind.roundToInt()} ${tr("كم/س", "km/h", "km/h")}"),
                muted, labelSize, modifier = Modifier.weight(.08f).fillMaxWidth())
            val days = weatherDays(data, now)
            Row(Modifier.fillMaxWidth().weight(.29f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (days.isEmpty()) {
                    FitBoardText(tr("التوقعات غير متاحة", "Forecast unavailable", "Vorhersage nicht verfügbar"), muted, labelSize,
                        modifier = Modifier.fillMaxSize())
                }
                days.forEach { day ->
                    val (dayIcon, _) = conditions(day.code, true)
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        FitBoardText(BoardDatePolicy.forecastLabel(day.date, now, lang, arabic, weatherZone(data)),
                            ink, labelSize + 1, FontWeight.Medium, modifier = Modifier.weight(.26f).fillMaxWidth())
                        FitBoardText(dayIcon, accent, titleSize, modifier = Modifier.weight(.26f).fillMaxWidth())
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            FitBoardText(digits("↑${day.high.roundToInt()}° ↓${day.low.roundToInt()}°"), ink, labelSize,
                                FontWeight.Medium, modifier = Modifier.weight(.26f).fillMaxWidth())
                        }
                        FitBoardText(day.rain?.let { digits("☔ $it%") }.orEmpty(), muted, labelSize - 1,
                            modifier = Modifier.weight(.22f).fillMaxWidth())
                    }
                }
            }
            val (updated, stale) = updatedWeatherText(data, state, lang, arabic, now)
            FitBoardText(updated, if (stale) accent else muted, labelSize - 1, modifier = Modifier.weight(.07f).fillMaxWidth())
        }
        FitBoardText("Open-Meteo · GeoNames", muted, (labelSize * .72f).toInt().coerceAtLeast(9), modifier = Modifier.weight(.06f).fillMaxWidth())
    }
}


@Composable
internal fun TvWeatherStrip(state: WeatherUi, lang: String, arabic: Boolean, now: Long, labelSize: Int,
    surface: Color, modifier: Modifier = Modifier) {
    val ink = boardTextColor("textColor")
    val muted = boardTextColor("mutedColor")
    val accent = boardTextColor("accentColor")
    val shape = RoundedCornerShape(Settings.int("corner").coerceIn(8, 32).dp)
    val data = state.data?.takeIf { now - it.fetchedAt in -60_000L..WeatherRepository.MAX_STALE_MS }
    fun tr(ar: String, en: String, de: String) = Tri(ar, en, de).get(lang)
    fun digits(value: String) = Fmt.digits(value, arabic)
    Row(modifier.background(surface, shape).border(1.dp, muted.copy(alpha = .23f), shape)
        .padding(4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (data == null) {
            FitBoardText(if (state.empty) tr("حدّد المدينة", "Set location", "Ort auswählen")
                else if (state.failure != null) tr("الطقس غير متاح", "Weather unavailable", "Wetter nicht verfügbar")
                else tr("جارٍ تحميل الطقس", "Loading weather", "Wetter wird geladen"), muted, labelSize, modifier = Modifier.fillMaxSize())
        } else {
            val (icon, description) = conditions(data.code, data.isDay)
            val (updated, stale) = updatedWeatherText(data, state, lang, arabic, now)
            Column(Modifier.weight(2f).fillMaxHeight()) {
                FitBoardText(data.location.label, accent, labelSize, modifier = Modifier.weight(1f))
                FitBoardText(digits("$icon  ${data.temperature.roundToInt()}°C · ${description.get(lang)}"), ink, labelSize + 3, FontWeight.Bold, modifier = Modifier.weight(1f))
            }
            Column(Modifier.weight(2f).fillMaxHeight()) {
                FitBoardText(digits("${tr("المحسوسة", "Feels", "Gefühlt")} ${data.feelsLike.roundToInt()}° · ${tr("الرطوبة", "Humidity", "Feuchte")} ${data.humidity}%"), ink, labelSize, modifier = Modifier.weight(1f))
                FitBoardText(digits("${tr("الرياح", "Wind", "Wind")} ${data.wind.roundToInt()} ${tr("كم/س", "km/h", "km/h")}"), muted, labelSize, modifier = Modifier.weight(1f))
            }
            weatherDays(data, now).take(3).forEach { day ->
                Column(Modifier.weight(1.2f).fillMaxHeight()) {
                    FitBoardText(BoardDatePolicy.forecastLabel(day.date, now, lang, arabic, weatherZone(data)), accent, labelSize, modifier = Modifier.weight(1f))
                    val rain = day.rain?.let { " ☔ $it%" }.orEmpty()
                    FitBoardText(digits("${conditions(day.code, true).first} ↑${day.high.roundToInt()}° ↓${day.low.roundToInt()}°$rain"), ink, labelSize, modifier = Modifier.weight(1f))
                }
            }
            Column(Modifier.weight(1.6f).fillMaxHeight()) {
                FitBoardText(updated, if (stale) accent else muted, labelSize, modifier = Modifier.weight(1f))
                FitBoardText("Open-Meteo · GeoNames", muted, labelSize - 2, modifier = Modifier.weight(1f))
            }
        }
    }
}
