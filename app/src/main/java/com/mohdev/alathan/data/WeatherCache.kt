package com.mohdev.alathan.data

import android.util.AtomicFile
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal object WeatherCache {
    fun encode(place: String, lang: String, data: WeatherData, raw: JSONObject): String =
        JSONObject().put("place", place).put("lang", lang).put("at", data.fetchedAt)
            .put("label", data.location.label).put("lat", data.location.latitude)
            .put("lon", data.location.longitude).put("forecast", raw).toString()

    fun decode(text: String, place: String, lang: String, now: Long): WeatherData? = runCatching {
        val obj = JSONObject(text)
        require(place.isNotBlank() && obj.getString("place") == place && obj.getString("lang") == lang)
        val at = obj.getLong("at")
        require(at in (now - WeatherRepository.MAX_STALE_MS)..now && at > 0)
        val loc = WeatherLocation(obj.getString("label"), obj.getDouble("lat"), obj.getDouble("lon"))
        require(loc.latitude in -90.0..90.0 && loc.longitude in -180.0..180.0)
        WeatherRepository.parseForecast(obj.getJSONObject("forecast"), loc, at)
    }.getOrNull()

    private val lock = Any()
    suspend fun access(context: android.content.Context, place: String, lang: String,
                       fresh: Pair<WeatherData, JSONObject>? = null): WeatherData? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            runCatching {
                val file = AtomicFile(File(context.noBackupFilesDir, "weather-v1.json"))
                if (place.isBlank()) {
                    file.delete()
                    null
                } else if (fresh == null) {
                    val bytes = file.openRead().use { input ->
                        require(input.channel.size() in 1L..2_100_000L)
                        input.readBytes()
                    }
                    decode(String(bytes, Charsets.UTF_8), place, lang, System.currentTimeMillis())
                        .also { if (it == null) file.delete() }
                } else {
                    val bytes = encode(place, lang, fresh.first, fresh.second).toByteArray()
                    val out = file.startWrite()
                    try {
                        out.write(bytes)
                        file.finishWrite(out)
                    } catch (e: Exception) {
                        file.failWrite(out)
                        throw e
                    }
                    fresh.first
                }
            }.getOrNull()
        }
    }
}
