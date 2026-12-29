// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import java.util.TimeZone

internal data class WeatherLocation(val label: String, val latitude: Double, val longitude: Double)
internal data class WeatherDay(val date: String, val low: Double, val high: Double, val code: Int, val rain: Int?)
internal data class WeatherData(
    val location: WeatherLocation,
    val temperature: Double,
    val feelsLike: Double,
    val humidity: Int,
    val wind: Double,
    val code: Int,
    val isDay: Boolean,
    val days: List<WeatherDay>,
    val fetchedAt: Long,
    val zoneId: String? = null,
)

internal enum class WeatherFailure { NOT_FOUND, AMBIGUOUS, INVALID, UNAVAILABLE }
internal class WeatherLocationException(val failure: WeatherFailure) : Exception()

/** Optional weather only. Never reads or writes prayer data, GPS or IP-based location. */
internal object WeatherRepository {
    const val REFRESH_MS = 600_000L
    const val MAX_STALE_MS = 6 * 3_600_000L

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
    private fun normalize(value: String) = Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)

    // Coordinates are entered as latitude, longitude using decimal points.
    // Reject malformed numeric coordinates instead of sending them to geocoding.
    internal fun coordinates(input: String): WeatherLocation? {
        val selected = input.trim().split('|')
        if (selected.size > 2 || (selected.size == 2 && selected[0].isBlank()))
            throw WeatherLocationException(WeatherFailure.INVALID)
        val numeric = selected.last().trim()
        val parts = numeric.split(',').map { it.trim() }
        val lat = parts.firstOrNull()?.toDoubleOrNull()
        if (lat == null && (parts.size != 2 || parts[1].toDoubleOrNull() == null)) {
            if (selected.size == 2) throw WeatherLocationException(WeatherFailure.INVALID)
            return null
        }
        val lon = parts.getOrNull(1)?.toDoubleOrNull()
        if (parts.size != 2 || lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0)
            throw WeatherLocationException(WeatherFailure.INVALID)
        val label = if (selected.size == 2) selected[0].trim() else "${parts[0]}, ${parts[1]}"
        return WeatherLocation(label, lat, lon)
    }

    /** A country code is explicit, never inferred from the device or mosque. */
    internal fun geocodingUrl(input: String, lang: String): String {
        val parts = input.trim().split(',').map { it.trim() }
        if (parts.size !in 1..2 || parts.any { it.isBlank() } || parts[0].length < 2)
            throw WeatherLocationException(WeatherFailure.INVALID)
        val suffix = parts.getOrNull(1)
        val country = suffix?.takeIf { it.matches(Regex("[A-Za-z]{2}")) }?.uppercase(Locale.ROOT)
        val query = if (country != null) parts[0] else input.trim()
        // A Latin city query in Arabic UI must not be compared with Arabic-localized results.
        val language = if (lang == "ar" && parts[0].any { it in 'A'..'Z' || it in 'a'..'z' }) "en"
            else lang.takeIf { it in listOf("ar", "en", "de") } ?: "en"
        return "https://geocoding-api.open-meteo.com/v1/search?name=${encode(query)}&count=100&language=$language" +
            (country?.let { "&countryCode=$it" } ?: "")
    }

    private fun candidates(json: JSONObject, input: String): List<Pair<String, WeatherLocation>> {
        val country = input.substringAfter(',', "").trim().takeIf { it.matches(Regex("[A-Za-z]{2}")) }
        val results = json.optJSONArray("results")
        val matches = mutableListOf<Pair<String, WeatherLocation>>()
        for (i in 0 until (results?.length() ?: 0)) {
            val item = results?.optJSONObject(i) ?: continue
            if (country != null && !item.optString("country_code").equals(country, ignoreCase = true)) continue
            val name = item.optString("name")
            val lat = item.optDouble("latitude")
            val lon = item.optDouble("longitude")
            if (name.isBlank() || lat !in -90.0..90.0 || lon !in -180.0..180.0) continue
            val label = listOf(name, item.optString("admin1"), item.optString("country_code"))
                .filter { it.isNotBlank() }.distinct().joinToString(", ").replace('|', ' ').take(180)
            matches.add(name to WeatherLocation(label, lat, lon))
        }
        return matches.distinctBy { it.second.latitude to it.second.longitude }
    }

    internal fun selectLocation(json: JSONObject, input: String): WeatherLocation {
        val city = input.substringBefore(',').trim()
        val choices = candidates(json, input).filter { normalize(it.first) == normalize(city) }
        return when (choices.size) {
            0 -> throw WeatherLocationException(WeatherFailure.NOT_FOUND)
            1 -> choices.single().second
            else -> throw WeatherLocationException(WeatherFailure.AMBIGUOUS)
        }
    }

    /** Fuzzy or translated matches are presented for explicit selection, never silently picked. */
    internal fun searchResults(json: JSONObject, input: String): List<WeatherLocation> =
        candidates(json, input).map { it.second }.take(30)

    internal fun selectedInput(place: WeatherLocation): String =
        "${place.label.replace('|', ' ').take(180)} | ${place.latitude}, ${place.longitude}"

    suspend fun search(input: String, lang: String): List<WeatherLocation> = withContext(Dispatchers.IO) {
        coordinates(input)?.let { listOf(it) } ?: searchResults(getJson(geocodingUrl(input, lang)), input)
    }

    private fun finite(value: Double): Double = value.also { require(it.isFinite()) }

    internal fun parseForecast(json: JSONObject, location: WeatherLocation, fetchedAt: Long): WeatherData {
        val current = json.getJSONObject("current")
        val daily = json.getJSONObject("daily")
        val dates = daily.getJSONArray("time")
        val lows = daily.getJSONArray("temperature_2m_min")
        val highs = daily.getJSONArray("temperature_2m_max")
        val codes = daily.getJSONArray("weather_code")
        val rains = daily.optJSONArray("precipitation_probability_max")
        require(dates.length() in 1..3 && lows.length() == dates.length() &&
            highs.length() == dates.length() && codes.length() == dates.length())
        val days = (0 until dates.length()).map { i ->
            val date = dates.getString(i)
            require(date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
            val low = finite(lows.getDouble(i))
            val high = finite(highs.getDouble(i))
            require(low <= high)
            WeatherDay(date, low, high, codes.getInt(i), rains?.optInt(i, -1)?.takeIf { it in 0..100 })
        }
        val humidity = current.getInt("relative_humidity_2m").also { require(it in 0..100) }
        val wind = finite(current.getDouble("wind_speed_10m")).also { require(it >= 0) }
        val day = current.getInt("is_day").also { require(it == 0 || it == 1) }
        return WeatherData(location, finite(current.getDouble("temperature_2m")),
            finite(current.getDouble("apparent_temperature")), humidity, wind,
            current.getInt("weather_code"), day == 1, days, fetchedAt,
            json.optString("timezone").takeIf { it.isNotBlank() && it in TimeZone.getAvailableIDs() })
    }

    suspend fun resolve(input: String, lang: String): WeatherLocation = withContext(Dispatchers.IO) {
        coordinates(input) ?: selectLocation(getJson(geocodingUrl(input, lang)), input)
    }

    suspend fun forecast(location: WeatherLocation): WeatherData = snapshot(location).first

    suspend fun snapshot(location: WeatherLocation): Pair<WeatherData, JSONObject> = withContext(Dispatchers.IO) {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=${location.latitude}&longitude=${location.longitude}" +
            "&current=temperature_2m,relative_humidity_2m,weather_code,apparent_temperature,wind_speed_10m,is_day" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
            "&temperature_unit=celsius&wind_speed_unit=kmh&timezone=auto&forecast_days=3"
        val raw = getJson(url)
        parseForecast(raw, location, System.currentTimeMillis()) to raw
    }

    // Fixed HTTPS endpoints, bounded responses, no redirects and no logging of location.
    private fun getJson(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8_000
        c.readTimeout = 8_000
        c.instanceFollowRedirects = false
        c.setRequestProperty("Accept", "application/json")
        try {
            check(c.responseCode == 200)
            val text = StringBuilder()
            c.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buffer = CharArray(4096)
                while (true) {
                    val n = reader.read(buffer)
                    if (n < 0) break
                    text.append(buffer, 0, n)
                    check(text.length <= 512_000)
                }
            }
            return JSONObject(text.toString()).also { check(!it.optBoolean("error")) }
        } finally {
            c.disconnect()
        }
    }
}
