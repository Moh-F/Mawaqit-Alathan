package com.mohdev.alathan.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeatherCacheTest {
    @Test fun offlineSnapshotIsScopedAndExpires() {
        val raw = JSONObject("""{"current":{"temperature_2m":7,"apparent_temperature":4,"relative_humidity_2m":92,"wind_speed_10m":11,"weather_code":61,"is_day":0},"daily":{"time":["2026-12-29"],"temperature_2m_min":[5],"temperature_2m_max":[9],"weather_code":[61]},"timezone":"Europe/Berlin"}""")
        val at = 100000000L
        val data = WeatherRepository.parseForecast(raw, WeatherLocation("Saarbrücken", 49.23, 7.0), at)
        val saved = WeatherCache.encode("Saarbrücken", "ar", data, raw)
        val end = at + WeatherRepository.MAX_STALE_MS
        assertEquals(data, WeatherCache.decode(saved, "Saarbrücken", "ar", end))
        assertNull(WeatherCache.decode(saved, "Berlin", "ar", at))
        assertNull(WeatherCache.decode(saved, "Saarbrücken", "de", at))
        assertNull(WeatherCache.decode(saved, "Saarbrücken", "ar", end + 1))
        assertNull(WeatherCache.decode(saved, "Saarbrücken", "ar", at - 1))
        assertNull(WeatherCache.decode("{", "Saarbrücken", "ar", at))
        assertNull(WeatherCache.decode(JSONObject(saved).put("forecast", JSONObject()).toString(), "Saarbrücken", "ar", at))
    }
}
