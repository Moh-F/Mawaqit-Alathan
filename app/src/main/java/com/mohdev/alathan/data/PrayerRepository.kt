// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data
import android.content.Context
import com.mohdev.alathan.core.AppLog
import com.mohdev.alathan.core.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

internal enum class PrayerFailure { MISSING_URL, INVALID_URL, CONNECTION, PAGE_FORMAT, DATE_ROW }
internal data class PrayerLoadResult(val today: DayTimes?, val tomorrow: DayTimes?, val failure: PrayerFailure?)
private class PrayerPageException(val failure: PrayerFailure) : Exception(failure.name)

object PrayerRepository {
    private const val UA = "Mozilla/5.0 (Linux; Android 9; AFTMM) AppleWebKit/537.36 Chrome/110 Safari/537.36 MawaqitAlathan"
    private fun dateKey(cal: Calendar): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    fun today(): String = dateKey(Calendar.getInstance())
    fun tomorrow(): String = dateKey((Calendar.getInstance().clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) })

    fun loadCache(ctx: Context, date: String, mosqueUrl: String): DayTimes? = runCatching {
        require(validMosqueUrl(mosqueUrl))
        val s = ctx.getSharedPreferences("prayer_cache", Context.MODE_PRIVATE).getString("day_$date", null) ?: return null
        DayTimes.fromJson(JSONObject(s)).takeIf { it.date == date && it.mosqueUrl == mosqueUrl && it.source == "mawaqit" }?.copy(stale = true)
    }.getOrNull()

    private fun saveCache(ctx: Context, d: DayTimes) {
        ctx.getSharedPreferences("prayer_cache", Context.MODE_PRIVATE).edit()
            .putString("day_${d.date}", d.toJson().toString()).apply()
    }
    private fun allowed(url: URL): Boolean = url.protocol == "https" &&
        url.host.lowercase(Locale.ROOT) in setOf("mawaqit.net", "www.mawaqit.net") &&
        url.userInfo == null && (url.port == -1 || url.port == 443)

    fun validMosqueUrl(u: String): Boolean = runCatching {
        val url = URL(u.trim())
        allowed(url) && url.path.split('/').any { it.isNotBlank() }
    }.getOrDefault(false)

    /** Follow only bounded HTTPS redirects for the same page (or its same-origin build script). */
    private fun httpGet(input: String, timeoutMs: Int = 10_000, samePath: Boolean = false): Pair<String, String> {
        val first = URL(input)
        var url = first
        repeat(4) {
            require(allowed(url)) { "Unexpected Mawaqit origin" }
            val c = url.openConnection() as HttpURLConnection
            c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept-Language", "en,ar;q=0.8,de;q=0.6")
            try {
                val status = c.responseCode
                if (status in setOf(301, 302, 303, 307, 308)) {
                    val location = c.getHeaderField("Location") ?: error("Missing redirect location")
                    val next = URL(url, location)
                    val matchesPage = if (samePath) first.path == next.path && first.host.equals(next.host, true)
                        else first.path.trimEnd('/').substringAfterLast('/') == next.path.trimEnd('/').substringAfterLast('/')
                    require(allowed(next) && matchesPage) { "Unexpected mosque page redirect" }
                    url = next
                } else {
                    if (status != 200) error("HTTP $status")
                    val buf = StringBuilder()
                    c.inputStream.bufferedReader(Charsets.UTF_8).use { r ->
                        val chunk = CharArray(8192)
                        while (true) {
                            val n = r.read(chunk)
                            if (n < 0) break
                            buf.append(chunk, 0, n)
                            check(buf.length <= 4_000_000) { "response too large" }
                        }
                    }
                    return buf.toString() to url.toString()
                }
            } finally { c.disconnect() }
        }
        error("Too many redirects")
    }

    /** Reads only exact date rows in the configured mosque's Mawaqit calendar. */
    internal suspend fun loadPair(ctx: Context, mosque: String = Settings.str("mosqueUrl").trim()): PrayerLoadResult = withContext(Dispatchers.IO) {
        if (mosque.isBlank()) return@withContext PrayerLoadResult(null, null, PrayerFailure.MISSING_URL)
        if (!validMosqueUrl(mosque)) {
            AppLog.w("times", "A valid https://mawaqit.net mosque page is required")
            return@withContext PrayerLoadResult(null, null, PrayerFailure.INVALID_URL)
        }
        val todayCal = Calendar.getInstance()
        val tomorrowCal = (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        val todayDate = dateKey(todayCal)
        val tomorrowDate = dateKey(tomorrowCal)
        var today: DayTimes? = null
        var tomorrow: DayTimes? = null
        var failure: PrayerFailure? = null
        var configSeen = false
        fun parse(conf: JSONObject): Boolean {
            configSeen = configSeen || conf.has("calendar")
            val now = System.currentTimeMillis()
            val candidate = PrayerParser.fromConfig(conf, todayCal, todayDate, now, mosque) ?: return false
            today = candidate
            tomorrow = PrayerParser.fromConfig(conf, tomorrowCal, tomorrowDate, now, mosque)
            return true
        }
        try {
            val (html, finalPage) = httpGet(mosque)
            coroutineContext.ensureActive()
            var parsed = PrayerParser.extractConfData(html)?.let(::parse) == true
            val payload = MawaqitPagePayload.payload(html)
            if (!parsed && payload != null) {
                parsed = MawaqitPagePayload.decode(payload)?.let(::parse) == true
                // If the public page's format key changed, read only its own referenced build scripts.
                if (!parsed && !configSeen) {
                    val start = System.nanoTime()
                    for (script in MawaqitPagePayload.scriptUrls(html, finalPage)) {
                        coroutineContext.ensureActive()
                        if (System.nanoTime() - start > 10_000_000_000L) break
                        val js = try { httpGet(script, timeoutMs = 3_000, samePath = true).first }
                        catch (e: Exception) { if (e is CancellationException) throw e; continue }
                        coroutineContext.ensureActive()
                        parsed = MawaqitPagePayload.keys(js).any { key -> MawaqitPagePayload.decode(payload, key)?.let(::parse) == true }
                        if (parsed || configSeen) break
                    }
                }
            }
            if (!parsed) throw PrayerPageException(if (configSeen) PrayerFailure.DATE_ROW else PrayerFailure.PAGE_FORMAT)
            coroutineContext.ensureActive()
            today?.let { saveCache(ctx, it) }
            tomorrow?.let { saveCache(ctx, it) }
            AppLog.i("times", "Loaded dated calendar rows from the configured Mawaqit page")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val cause = (e as? PrayerPageException)?.failure ?: PrayerFailure.CONNECTION
            failure = cause
            AppLog.e("times", "Mawaqit page failed: ${cause.name}: ${e.message}", e)
        }
        if (today == null) today = loadCache(ctx, todayDate, mosque)?.copy(stale = true)
        if (tomorrow == null) tomorrow = loadCache(ctx, tomorrowDate, mosque)?.copy(stale = true)
        PrayerLoadResult(today, tomorrow, failure)
    }
}
