// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data
import android.content.Context
import com.mohdev.alathan.core.AppLog
import com.mohdev.alathan.core.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object PrayerRepository {
    private const val UA = "Mozilla/5.0 (Linux; Android 9; AFTMM) AppleWebKit/537.36 Chrome/110 Safari/537.36 MawaqitAlathan"
    private fun dateKey(cal: Calendar): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    fun today(): String = dateKey(Calendar.getInstance())
    fun tomorrow(): String = dateKey((Calendar.getInstance().clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) })

    fun loadCache(ctx: Context, date: String, mosqueUrl: String): DayTimes? = runCatching {
        require(validMosqueUrl(mosqueUrl))
        val s = ctx.getSharedPreferences("prayer_cache", Context.MODE_PRIVATE).getString("day_$date", null) ?: return null
        DayTimes.fromJson(JSONObject(s)).takeIf { it.date == date && it.mosqueUrl == mosqueUrl && it.source == "mawaqit" }
    }.getOrNull()

    private fun saveCache(ctx: Context, d: DayTimes) {
        ctx.getSharedPreferences("prayer_cache", Context.MODE_PRIVATE).edit()
            .putString("day_${d.date}", d.toJson().toString()).apply()
    }
    fun validMosqueUrl(u: String): Boolean = runCatching {
        val url = URL(u.trim())
        url.protocol == "https" && site(url) == "mawaqit.net"
    }.getOrDefault(false)

    /** Still the configured page: https, mawaqit.net and the same last path part, which names the mosque ("/ar/x" = "/ar/m/x"). */
    internal fun samePage(configured: String, actual: String): Boolean = runCatching {
        val slug = lastPart(URL(configured.trim()))
        validMosqueUrl(actual) && slug.isNotEmpty() && slug.equals(lastPart(URL(actual.trim())), ignoreCase = true)
    }.getOrDefault(false)

    private fun site(url: URL) = url.host.lowercase(Locale.ROOT).removePrefix("www.")
    private fun lastPart(url: URL) = url.path.trimEnd('/').substringAfterLast('/')

    /** A redirect is followed only to the same mosque's page: another mosque's times are never used. */
    private fun httpGet(page: String, timeoutMs: Int = 10_000): String {
        var at = page
        repeat(5) {
            val (body, next) = request(at, timeoutMs)
            if (body != null) return body
            at = URL(URL(at), next!!).toString()
            check(samePage(page, at)) { "page redirects to another page" }
        }
        error("too many redirects")
    }

    /** The page's text, or where it redirects to. */
    private fun request(url: String, timeoutMs: Int): Pair<String?, String?> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = false
        c.connectTimeout = timeoutMs; c.readTimeout = timeoutMs
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept-Language", "en,ar;q=0.8,de;q=0.6")
        try {
            val status = c.responseCode
            if (status in setOf(301, 302, 303, 307, 308)) c.getHeaderField("Location")?.let { return null to it }
            if (status != 200) throw IllegalStateException("HTTP $status")
            val buf = StringBuilder()
            c.inputStream.bufferedReader(Charsets.UTF_8).use { r ->
                val chunk = CharArray(8192)
                while (true) {
                    val n = r.read(chunk)
                    if (n < 0) break
                    buf.append(chunk, 0, n)
                    if (buf.length > 4_000_000) throw IllegalStateException("response too large")
                }
            }
            return buf.toString() to null
        } finally { c.disconnect() }
    }

    /** The page's encoding key changed: take the new one from the build scripts this page itself loads. */
    private fun configWithNewKey(html: String, page: String): JSONObject? {
        val payload = MawaqitPagePayload.payload(html) ?: return null
        if (MawaqitPagePayload.decode(payload) != null) return null      // the known key fits, only the row is missing
        val start = System.nanoTime()
        for (script in MawaqitPagePayload.scriptUrls(html, page)) {
            if (System.nanoTime() - start > 10_000_000_000L) break
            val js = runCatching { httpGet(script, 3_000) }.getOrNull() ?: continue
            MawaqitPagePayload.keys(js).firstNotNullOfOrNull { MawaqitPagePayload.decode(payload, it) }?.let { return it }
        }
        return null
    }

    /** Reads only exact date rows in the configured mosque's Mawaqit calendar. */
    suspend fun loadPair(ctx: Context): Pair<DayTimes?, DayTimes?> = withContext(Dispatchers.IO) {
        val mosque = Settings.str("mosqueUrl").trim()
        if (!validMosqueUrl(mosque)) {
            AppLog.w("times", "A valid https://mawaqit.net mosque page is required")
            return@withContext null to null
        }
        val todayCal = Calendar.getInstance()
        val tomorrowCal = (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
        val todayDate = dateKey(todayCal)
        val tomorrowDate = dateKey(tomorrowCal)
        var today: DayTimes? = null
        var tomorrow: DayTimes? = null
        runCatching {
            val html = httpGet(mosque)
            val now = System.currentTimeMillis()
            today = PrayerParser.fromMawaqit(html, todayCal, todayDate, now, mosque)
            tomorrow = PrayerParser.fromMawaqit(html, tomorrowCal, tomorrowDate, now, mosque)
            if (today == null) configWithNewKey(html, mosque)?.let { conf ->
                today = PrayerParser.fromConfig(conf, todayCal, todayDate, now, mosque)
                tomorrow = PrayerParser.fromConfig(conf, tomorrowCal, tomorrowDate, now, mosque)
            }
            if (today == null) throw IllegalStateException("Mawaqit calendar has no valid row for $todayDate")
            saveCache(ctx, today!!)
            if (tomorrow != null) saveCache(ctx, tomorrow!!)
            AppLog.i("times", "Loaded dated calendar rows from Mawaqit")
        }.onFailure { AppLog.e("times", "Mawaqit page failed: ${it.message}", it) }
        if (today == null) today = loadCache(ctx, todayDate, mosque)?.copy(stale = true)
        if (tomorrow == null) tomorrow = loadCache(ctx, tomorrowDate, mosque)?.copy(stale = true)
        today to tomorrow
    }
}
