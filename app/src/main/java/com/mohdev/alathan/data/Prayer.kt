// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data
import org.json.JSONArray
import org.json.JSONObject

/** Times are from one dated Mawaqit calendar row. */
data class Prayer(val id: String, val time: String, val iqama: String?)
data class DayTimes(
    val date: String, val prayers: List<Prayer>, val source: String, val mosque: String?,
    val jumua: String?, val fetchedAt: Long, val mosqueUrl: String, val stale: Boolean = false,
    val hijriAdjustment: Int? = null, val imsakBeforeFajr: Int? = null,
    val hijriDateForceTo30: Boolean? = null,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("date", date).put("source", source).put("mosque", mosque ?: JSONObject.NULL)
        .put("jumua", jumua ?: JSONObject.NULL).put("fetchedAt", fetchedAt).put("mosqueUrl", mosqueUrl)
        .put("hijriAdjustment", hijriAdjustment ?: JSONObject.NULL)
        .put("imsakBeforeFajr", imsakBeforeFajr ?: JSONObject.NULL)
        .put("hijriDateForceTo30", hijriDateForceTo30 ?: JSONObject.NULL)
        .put("prayers", JSONArray().also { a ->
            prayers.forEach { a.put(JSONObject().put("id", it.id).put("time", it.time).put("iqama", it.iqama ?: JSONObject.NULL)) }
        })
    companion object {
        fun fromJson(o: JSONObject): DayTimes {
            require(o.getString("source") == "mawaqit") { "Unsupported prayer source" }
            val mosqueUrl = o.getString("mosqueUrl")
            require(mosqueUrl.isNotBlank()) { "Missing mosque URL" }
            val arr = o.getJSONArray("prayers")
            val list = (0 until arr.length()).map {
                val p = arr.getJSONObject(it)
                Prayer(p.getString("id"), p.getString("time"), if (p.isNull("iqama")) null else p.getString("iqama"))
            }
            require(list.map { it.id } == PRAYER_IDS || list.map { it.id } == PRAYER_IDS.filterNot { id -> id == "sunrise" }) { "Invalid prayer list" }
            return DayTimes(o.getString("date"), list, "mawaqit",
                if (o.isNull("mosque")) null else o.getString("mosque"),
                if (o.isNull("jumua")) null else o.getString("jumua"),
                o.optLong("fetchedAt", 0L), mosqueUrl,
                hijriAdjustment = o.opt("hijriAdjustment")?.toString()?.toIntOrNull()?.takeIf { it in -2..2 },
                imsakBeforeFajr = o.opt("imsakBeforeFajr")?.toString()?.toIntOrNull()?.takeIf { it in 1..60 },
                hijriDateForceTo30 = parseMosqueBoolean(o.opt("hijriDateForceTo30")))
        }
    }
}
val PRAYER_IDS = listOf("fajr", "sunrise", "dhuhr", "asr", "maghrib", "isha")

internal fun parseMosqueBoolean(raw: Any?): Boolean? = when (raw?.toString()?.lowercase()) {
    "true", "1" -> true
    "false", "0" -> false
    else -> null
}
