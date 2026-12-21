// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data

import org.json.JSONObject
import java.net.URI
import java.net.InetAddress
import java.net.Inet4Address
import java.net.Inet6Address
import java.security.MessageDigest
import java.util.Locale

internal data class PhotoCredit(
    val title: String, val artist: String = "", val license: String = "",
    val sourceUrl: String = "", val licenseUrl: String = "", val attribution: String = "",
    val extraCredit: String = "", val customHost: String = "", val bundled: Boolean = false,
) {
    val isCustom get() = customHost.isNotEmpty()
}

internal data class PhotoCandidate(val imageUrl: String, val credit: PhotoCredit)

/** Pure policy shared by network and unit tests. No prayer data or location enters this flow. */
internal object PhotoPolicy {
    const val MAX_LINKS = 10
    const val MAX_LINK_TEXT = 3000
    const val MAX_IMAGE_BYTES = 8 * 1024 * 1024
    const val MAX_JSON_BYTES = 1024 * 1024
    const val MAX_DECODE_PIXELS = 3_000_000L
    const val MAX_EDGE = 2048
    private val wikiLicense = Regex("CC BY(-SA)? (2\\.0|2\\.5|3\\.0|4\\.0)")

    /** Require HTTPS, no embedded credentials, nonstandard ports, or local-only names. */
    fun httpsUri(raw: String): URI? = runCatching {
        require(raw.length in 1..2048 && raw.none { it.isWhitespace() || it.isISOControl() })
        val u = URI(raw)
        val host = u.host?.lowercase(Locale.ROOT) ?: error("host")
        require(u.scheme.equals("https", true) && u.rawUserInfo == null && (u.port == -1 || u.port == 443) && u.rawFragment == null)
        require(host.contains('.') && !host.endsWith('.') && ':' !in host)
        require(host.none { it.isWhitespace() } && !host.all { it.isDigit() || it == '.' })
        require(listOf(".localhost", ".local", ".lan", ".internal", ".home", ".test", ".invalid").none { host.endsWith(it) })
        u
    }.getOrNull()

    fun links(raw: String): List<String>? {
        if (raw.length > MAX_LINK_TEXT) return null
        val list = raw.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.distinct()
        if (list.isEmpty() || list.size > MAX_LINKS || list.any { httpsUri(it) == null }) return null
        return list
    }

    /** Reject local, private, multicast and special-use DNS results before opening a connection. */
    fun publicAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
            address.isSiteLocalAddress || address.isMulticastAddress) return false
        val b = address.address.map { it.toInt() and 255 }
        return when (address) {
            is Inet4Address -> when {
                b[0] == 0 || b[0] >= 224 -> false
                b[0] == 100 && b[1] in 64..127 -> false
                b[0] == 192 && b[1] == 0 -> false
                b[0] == 192 && b[1] == 168 -> false
                b[0] == 198 && b[1] in 18..19 -> false
                b[0] == 198 && b[1] == 51 && b[2] == 100 -> false
                b[0] == 203 && b[1] == 0 && b[2] == 113 -> false
                else -> true
            }
            is Inet6Address -> (b[0] and 0xe0) == 0x20 && !(b[0] == 0x20 && b[1] == 1 && b[2] == 0x0d && b[3] == 0xb8)
            else -> false
        }
    }

    fun sourceKey(source: String, links: List<String>): String =
        MessageDigest.getInstance("SHA-256").digest((source + "\n" + links.joinToString("\n")).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(Locale.US, it.toInt() and 255) }

    fun validWikiCredit(c: PhotoCredit): Boolean {
        if (c.isCustom || c.bundled || c.title.isBlank()) return false
        val source = httpsUri(c.sourceUrl) ?: return false
        val license = httpsUri(c.licenseUrl) ?: return false
        if (!source.host.equals("commons.wikimedia.org", true) || !source.path.startsWith("/wiki/File:")) return false
        if (!license.host.equals("creativecommons.org", true) && !license.host.equals("www.creativecommons.org", true)) return false
        val match = wikiLicense.matchEntire(c.license)
        return when {
            match != null -> {
                val kind = if (match.groupValues[1].isEmpty()) "by" else "by-sa"
                val version = match.groupValues[2]
                (c.artist.isNotBlank() || c.attribution.isNotBlank()) && license.path.trimEnd('/') == "/licenses/$kind/$version"
            }
            c.license == "CC0" || c.license == "CC0 1.0" -> license.path.trimEnd('/') == "/publicdomain/zero/1.0"
            else -> false
        }
    }

    /** Only raster, landscape Commons thumbnails with a recognized license and attribution. */
    fun wikiCandidates(json: JSONObject, plain: (String) -> String): List<PhotoCandidate> {
        val pages = json.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        return pages.keys().asSequence().mapNotNull { key ->
            val page = pages.optJSONObject(key) ?: return@mapNotNull null
            val ii = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: return@mapNotNull null
            val w = ii.optInt("width", 0)
            val h = ii.optInt("height", 0)
            if (w < 1600 || h <= 0 || w.toLong() * 5 < h.toLong() * 6) return@mapNotNull null
            if (ii.optString("mime") !in setOf("image/jpeg", "image/png", "image/webp")) return@mapNotNull null
            val url = ii.optString("thumburl")
            if (!httpsUri(url)?.host.equals("upload.wikimedia.org", true)) return@mapNotNull null
            val meta = ii.optJSONObject("extmetadata") ?: return@mapNotNull null
            fun value(name: String) = meta.optJSONObject(name)?.optString("value").orEmpty()
            fun clean(name: String) = plain(value(name)).trim()
            val title = clean("ObjectName").ifBlank { page.optString("title").removePrefix("File:") }
            val credit = PhotoCredit(title, clean("Artist"), clean("LicenseShortName"),
                ii.optString("descriptionurl").replaceFirst("http://commons.wikimedia.org/", "https://commons.wikimedia.org/"),
                value("LicenseUrl").trim().replaceFirst("http://creativecommons.org/", "https://creativecommons.org/").replaceFirst("http://www.creativecommons.org/", "https://www.creativecommons.org/"),
                clean("Attribution"), clean("Credit"))
            // Large or missing attribution is not silently discarded.
            if (listOf(credit.title, credit.artist, credit.attribution, credit.extraCredit).any { it.length > 1000 }) return@mapNotNull null
            PhotoCandidate(url, credit).takeIf { validWikiCredit(credit) }
        }.distinctBy { it.imageUrl }.toList()
    }

    /** Bound decompressed memory; null means corrupt or unreasonable source dimensions. */
    fun sampleSize(width: Int, height: Int): Int? {
        if (width <= 0 || height <= 0 || width > 20_000 || height > 20_000 || width.toLong() * height > 60_000_000L) return null
        var sample = 1
        while ((width.toLong() + sample - 1) / sample > MAX_EDGE ||
            (height.toLong() + sample - 1) / sample > MAX_EDGE ||
            ((width.toLong() + sample - 1) / sample) * ((height.toLong() + sample - 1) / sample) > MAX_DECODE_PIXELS) sample *= 2
        return sample
    }
}
