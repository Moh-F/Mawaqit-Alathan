// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.Base64
import java.util.Calendar

class MawaqitPagePayloadTest {
    private val source = "https://mawaqit.net/ar/test-mosque"
    private val key = "k3Yq9vT2mW8xR4pL7nB1cZ6hJ0sD5fGa"
    private fun conf(): JSONObject {
        val calendar = JSONArray().apply { repeat(12) { put(JSONObject()) } }
        calendar.getJSONObject(11).put("21", JSONArray(listOf("06:30", "08:20", "12:31", "14:20", "16:37", "18:07")))
        calendar.getJSONObject(11).put("22", JSONArray(listOf("06:31", "08:20", "12:31", "14:20", "16:38", "18:08")))
        val iqama = JSONArray().apply { repeat(12) { put(JSONObject()) } }
        iqama.getJSONObject(11).put("21", JSONArray(List(5) { "+5" }))
        return JSONObject().put("name", "مسجد اختباري").put("calendar", calendar).put("iqamaCalendar", iqama)
            .put("times", JSONArray(listOf("01:00", "02:00", "03:00", "04:00", "05:00")))
    }
    private fun encode(json: JSONObject, formatKey: String = key): String {
        val plain = json.toString().toByteArray(Charsets.UTF_8)
        val salt = ByteArray(16) { (it * 17).toByte() }
        val payload = salt + ByteArray(plain.size) { i ->
            (plain[i].toInt() xor salt[i % 16].toInt() xor formatKey[i % 32].code).toByte()
        }
        return Base64.getEncoder().encodeToString(payload)
    }
    private fun html(payload: String) = """<html><script id='screen-payload' type="application/octet-stream">
        $payload
        </script></html>"""
    private fun day(d: Int) = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, d, 12, 0, 0) }

    @Test fun publicPagePayloadReadsExactRowsAndArabicName() {
        val p = html(encode(conf()))
        val today = PrayerParser.fromMawaqit(p, day(21), "2026-12-21", 0L, source)!!
        assertEquals(listOf("06:30", "08:20", "12:31", "14:20", "16:37", "18:07"), today.prayers.map { it.time })
        assertEquals("06:35", today.prayers.first().iqama)
        assertEquals("مسجد اختباري", today.mosque)
        assertEquals(source, today.mosqueUrl)
        val next = PrayerParser.fromMawaqit(p, day(22), "2026-12-22", 0L, source)!!
        assertEquals("06:31", next.prayers.first().time)
        assertNull(PrayerParser.fromMawaqit(p, day(23), "2026-12-23", 0L, source))
    }

    @Test fun changedKeyOnlyAcceptedWhenSuppliedByReferencedScript() {
        val changed = "ABCDEFGHIJKLMNOPQRSTUVWXYZ123456"
        val payload = encode(conf(), changed)
        assertNull(MawaqitPagePayload.decode(payload))
        assertEquals("مسجد اختباري", MawaqitPagePayload.decode(payload, changed)?.optString("name"))
        assertNull(MawaqitPagePayload.decode("invalid!"))
        assertEquals(listOf(changed), MawaqitPagePayload.keys("""document.getElementById("screen-payload");const k="$changed";"""))
        assertTrue(MawaqitPagePayload.keys("""const k="$changed";""").isEmpty())
    }

    @Test fun scriptsAreBoundedToBuildFilesOfSameOrigin() {
        val page = """<script src="/build/mosque.1.js"></script><script src="/build/3109.2.js"></script>
            <script src="https://elsewhere.test/build/3109.js"></script><script src="/build/../x.js"></script>"""
        assertEquals(listOf("https://mawaqit.net/build/3109.2.js", "https://mawaqit.net/build/mosque.1.js"),
            MawaqitPagePayload.scriptUrls(page, source))
    }
}
