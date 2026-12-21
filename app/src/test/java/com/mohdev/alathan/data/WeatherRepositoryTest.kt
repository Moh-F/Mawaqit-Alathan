// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class WeatherRepositoryTest {
    @Test fun coordinatesAreManualAndRangeChecked() {
        val place = WeatherRepository.coordinates("49.24, 6.99")!!
        assertEquals(49.24, place.latitude, 0.0001)
        assertEquals(6.99, place.longitude, 0.0001)
        assertNull(WeatherRepository.coordinates("Berlin, DE"))
        assertEquals(WeatherFailure.INVALID, (runCatching {
            WeatherRepository.coordinates("91, 6")
        }.exceptionOrNull() as WeatherLocationException).failure)
        assertEquals(WeatherFailure.INVALID, (runCatching {
            WeatherRepository.coordinates("NaN, 6")
        }.exceptionOrNull() as WeatherLocationException).failure)
    }

    @Test fun geocodingEncodesCityAndFiltersExplicitCountry() {
        val url = WeatherRepository.geocodingUrl("Saarbrücken, DE", "de")
        assertTrue(url.startsWith("https://geocoding-api.open-meteo.com/v1/search?"))
        assertTrue(url.contains("name=Saarbr%C3%BCcken"))
        assertTrue(url.contains("countryCode=DE"))
        assertFalse(url.contains("mawaqit"))
    }

    private val cities = JSONObject("""{"results":[
        {"name":"Berlin","country_code":"DE","admin1":"Berlin","latitude":52.5,"longitude":13.4},
        {"name":"Berlin","country_code":"US","admin1":"New Hampshire","latitude":44.5,"longitude":-71.2},
        {"name":"Berliner","country_code":"DE","latitude":50.1,"longitude":9.2}
    ]}""")

    @Test fun ambiguousCityIsNeverResolvedByPopularity() {
        val error = runCatching { WeatherRepository.selectLocation(cities, "Berlin") }.exceptionOrNull()
        assertEquals(WeatherFailure.AMBIGUOUS, (error as WeatherLocationException).failure)
        val place = WeatherRepository.selectLocation(cities, "Berlin, DE")
        assertEquals(52.5, place.latitude, 0.01)
        assertTrue(place.label.contains("DE"))
        val prefix = runCatching { WeatherRepository.selectLocation(cities, "Berli") }.exceptionOrNull()
        assertEquals(WeatherFailure.NOT_FOUND, (prefix as WeatherLocationException).failure)
    }

    @Test fun latinCityUsesNonArabicResponseAndSearchAllowsExplicitSelection() {
        val url = WeatherRepository.geocodingUrl("Saarbrücken", "ar")
        assertTrue(url.contains("language=en"))
        val translated = JSONObject("""{"results":[
            {"name":"زاربروكن","country_code":"DE","admin1":"Saarland","latitude":49.24,"longitude":6.99}
        ]}""")
        val city = WeatherRepository.searchResults(translated, "Saarbrücken, DE").single()
        assertEquals(city, WeatherRepository.coordinates(WeatherRepository.selectedInput(city)))
        assertTrue(WeatherRepository.searchResults(translated, "Saarbrücken, FR").isEmpty())
        assertEquals(2, WeatherRepository.searchResults(cities, "Berlin").count { it.label.startsWith("Berlin,") })
    }

    @Test fun forecastParsesCurrentAndThreeDatedDailyRows() {
        val response = JSONObject("""{
            "timezone":"Europe/Berlin",
            "current":{"temperature_2m":4.3,"apparent_temperature":1.1,"relative_humidity_2m":80,"wind_speed_10m":14.4,"weather_code":61,"is_day":0},
            "daily":{"time":["2026-12-20","2026-12-21","2026-12-22"],
            "temperature_2m_min":[-2.0,1.0,2.0],"temperature_2m_max":[6.0,7.0,8.0],
            "weather_code":[61,3,71],"precipitation_probability_max":[80,null,20]}
        }""")
        val location = WeatherLocation("Test", 49.0, 7.0)
        val data = WeatherRepository.parseForecast(response, location, 123L)
        assertEquals(location, data.location)
        assertEquals(4.3, data.temperature, 0.01)
        assertFalse(data.isDay)
        assertEquals(80, data.humidity)
        assertEquals(3, data.days.size)
        assertEquals("2026-12-20", data.days.first().date)
        assertEquals(-2.0, data.days.first().low, 0.01)
        assertEquals(80, data.days.first().rain)
        assertNull(data.days[1].rain)
        assertEquals(123L, data.fetchedAt)
        assertEquals("Europe/Berlin", data.zoneId)
        response.getJSONObject("current").remove("temperature_2m")
        assertTrue(runCatching { WeatherRepository.parseForecast(response, location, 123L) }.isFailure)
    }
}
