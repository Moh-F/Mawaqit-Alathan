// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.core

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mohdev.alathan.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Anonymous usage statistics + remote control from the shared dashboard of all apps (Cloudflare, see the FA-IPTV
 * repository, folder dashboard/). Sends at start and every 12 h: random id, version, device type/model, Android
 * version, language. Nothing else. Off with the setting "stats". The answer can carry a message from the developer,
 * a minimum version (forced update) or a block of this device.
 */
object Stats {
    private const val URL_BASE = "https://apps-dashboard.moh-online83.workers.dev"
    private const val APP = "mawaqit-alathan"

    var message by mutableStateOf<String?>(null)
    var warn by mutableStateOf(false)
    var minBuild by mutableStateOf(0)
    var blocked by mutableStateOf(false)
    private var messageId = ""

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("stats", Context.MODE_PRIVATE)

    fun id(ctx: Context): String {
        val p = prefs(ctx)
        return p.getString("id", null) ?: UUID.randomUUID().toString().replace("-", "").also { p.edit().putString("id", it).apply() }
    }

    suspend fun ping(ctx: Context, lang: String) = withContext(Dispatchers.IO) {
        if (!Settings.bool("stats")) return@withContext
        runCatching {
            val ui = ctx.resources.configuration
            val tv = (ui.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION
            val body = JSONObject()
                .put("app", APP).put("id", id(ctx))
                .put("ver", BuildConfig.VERSION_NAME).put("build", BuildConfig.VERSION_CODE)
                .put("kind", if (tv) "tv" else if (ui.smallestScreenWidthDp >= 600) "tablet" else "phone")
                .put("model", "${Build.MANUFACTURER} ${Build.MODEL}".take(60)).put("android", Build.VERSION.RELEASE)
                .put("lang", lang)
            val c = URL("$URL_BASE/v1/ping").openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 8000; c.readTimeout = 8000; c.doOutput = true; c.requestMethod = "POST"
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
                if (c.responseCode != 200) return@runCatching
                val o = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                minBuild = o.optInt("minBuild")
                blocked = o.optBoolean("blocked")
                o.optJSONObject("message")?.let { m ->
                    val id = m.optString("id")
                    if (id.isNotBlank() && id != prefs(ctx).getString("seen", "")) {
                        fun t(k: String) = m.optString(k).takeIf { it.isNotBlank() && it != "null" }
                        val text = t(lang) ?: t("en") ?: t("ar") ?: t("de")
                        if (text != null) { messageId = id; warn = m.optString("level") == "warn"; message = text }
                    }
                }
            } finally { c.disconnect() }
        }.onFailure { AppLog.w("stats", "ping failed: ${it.message}") }
    }

    fun seen(ctx: Context) { prefs(ctx).edit().putString("seen", messageId).apply(); message = null }
}
