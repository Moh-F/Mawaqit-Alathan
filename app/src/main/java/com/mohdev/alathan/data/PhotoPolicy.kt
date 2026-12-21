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
    // Commons now advertises thumbnails on thumb.wikimedia.org (T427465).
    // Keep an exact shared allowlist for selection, redirects, and persisted frames.
    val WIKI_IMAGE_HOSTS = setOf("upload.wikimedia.org", "thumb.wikimedia.org")
    private val WIKI_ORIGINAL_HOSTS = setOf("upload.wikimedia.org")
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

    internal data class WikiSelection(val candidates: List<PhotoCandidate>, val pages: Int, val rejected: Map<String, Int>) {
        fun summary(): String = "pages=$pages eligible=${candidates.size}" +
            rejected.entries.joinToString("", prefix = if (rejected.isEmpty()) "" else " rejected:") { " ${it.key}=${it.value}" }
    }

    /** Normalize only recognized Wikimedia or Creative Commons HTTPS hosts.
     * API metadata sometimes uses protocol-relative or legacy HTTP links.
     */
    private fun canonicalHttps(raw: String, hosts: Set<String>): String? {
        val normalized = when {
            raw.startsWith("//") -> "https:$raw"
            raw.startsWith("http://") -> "https://" + raw.removePrefix("http://")
            else -> raw
        }
        val uri = httpsUri(normalized) ?: return null
        return normalized.takeIf { uri.host.lowercase(Locale.ROOT) in hosts }
    }

    private fun commonsSource(page: JSONObject, ii: JSONObject): String? {
        val source = canonicalHttps(ii.optString("descriptionurl"), setOf("commons.wikimedia.org"))
        if (source != null && httpsUri(source)?.path?.startsWith("/wiki/File:") == true) return source
        // Some imageinfo responses omit descriptionurl or provide a short ID link.
        // Derive the canonical file page from the Commons namespace/title, never from an arbitrary host.
        val title = page.optString("title")
        if (page.optInt("ns", -1) != 6 || !title.startsWith("File:") || title.length <= 5) return null
        return runCatching { URI("https", "commons.wikimedia.org", "/wiki/" + title.replace(' ', '_'), null).toASCIIString() }
            .getOrNull()?.let { canonicalHttps(it, setOf("commons.wikimedia.org")) }
    }

    /** Accept both documented API response shapes, retaining rejection counts for troubleshooting. */
    fun inspectWikiCandidates(json: JSONObject, plain: (String) -> String): WikiSelection {
        val query = json.optJSONObject("query")
        val objectPages = query?.optJSONObject("pages")
        val arrayPages = query?.optJSONArray("pages")
        val pages = when {
            objectPages != null -> objectPages.keys().asSequence().mapNotNull { objectPages.optJSONObject(it) }.toList()
            arrayPages != null -> (0 until arrayPages.length()).mapNotNull { arrayPages.optJSONObject(it) }
            else -> emptyList()
        }
        val rejected = linkedMapOf<String, Int>()
        fun reject(reason: String): PhotoCandidate? {
            rejected[reason] = (rejected[reason] ?: 0) + 1
            return null
        }
        val accepted = pages.mapNotNull { page ->
            val ii = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: return@mapNotNull reject("imageinfo")
            val w = ii.optInt("width", 0)
            val h = ii.optInt("height", 0)
            if (w < 1600 || h <= 0 || w.toLong() * 5 < h.toLong() * 6) return@mapNotNull reject("dimensions")
            if (ii.optString("mime") !in setOf("image/jpeg", "image/png", "image/webp")) return@mapNotNull reject("mime")
            val thumb = canonicalHttps(ii.optString("thumburl"), WIKI_IMAGE_HOSTS)
            // A missing thumbnail is not fatal for a raster original that fits both download
            // and decode budgets. Do not select an unbounded or untrusted original.
            val url = thumb ?: ii.optLong("size", 0).takeIf { it in 1L..MAX_IMAGE_BYTES.toLong() && sampleSize(w, h) != null }
                ?.let { canonicalHttps(ii.optString("url"), WIKI_ORIGINAL_HOSTS) }
                ?: return@mapNotNull reject("image-url")
            val meta = ii.optJSONObject("extmetadata") ?: return@mapNotNull reject("metadata")
            fun value(name: String) = meta.optJSONObject(name)?.optString("value").orEmpty()
            fun clean(name: String) = plain(value(name)).trim()
            val title = clean("ObjectName").ifBlank { page.optString("title").removePrefix("File:") }
            val source = commonsSource(page, ii) ?: return@mapNotNull reject("source-url")
            val licenseUrl = canonicalHttps(value("LicenseUrl").trim(), setOf("creativecommons.org", "www.creativecommons.org"))
                ?: return@mapNotNull reject("license-url")
            val licenseName = clean("LicenseShortName").replace(Regex("[\\s\\u00A0\\u202F]+"), " ")
            val credit = PhotoCredit(title, clean("Artist"), licenseName, source, licenseUrl, clean("Attribution"), clean("Credit"))
            // Large or missing attribution is not silently discarded.
            if (listOf(credit.title, credit.artist, credit.attribution, credit.extraCredit).any { it.length > 1000 }) return@mapNotNull reject("credit-length")
            if (!validWikiCredit(credit)) return@mapNotNull reject("license-or-credit")
            PhotoCandidate(url, credit)
        }.distinctBy { it.imageUrl }
        return WikiSelection(accepted, pages.size, rejected)
    }

    fun wikiCandidates(json: JSONObject, plain: (String) -> String): List<PhotoCandidate> =
        inspectWikiCandidates(json, plain).candidates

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
