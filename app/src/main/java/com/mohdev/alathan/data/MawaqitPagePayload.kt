// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data

import org.json.JSONObject
import java.net.URL
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/**
 * The public mosque display page now serializes its configuration in a screen-payload script.
 * Format shared with the user-owned Tizen client; no authentication or alternative time provider.
 */
internal object MawaqitPagePayload {
    private const val MAX_PAYLOAD = 4_000_000
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private const val INITIAL_PAGE_FORMAT_KEY = "k3Yq9vT2mW8xR4pL7nB1cZ6hJ0sD5fGa"
    private val payloadTag = Regex("""<script\b(?=[^>]*\bid\s*=\s*["']screen-payload["'])[^>]*>([^<]+)</script\s*>""", RegexOption.IGNORE_CASE)
    private val scriptTag = Regex("""<script\b[^>]*\bsrc\s*=\s*["'](/build/[A-Za-z0-9._/-]+\.js)["'][^>]*>""", RegexOption.IGNORE_CASE)
    private val keyPattern = Regex("""["']([A-Za-z0-9]{32})["']""")

    fun payload(html: String): String? = payloadTag.find(html)?.groupValues?.get(1)
        ?.filterNot(Char::isWhitespace)?.takeIf { it.length in 24..MAX_PAYLOAD }

    /** Small pure Base64 decoder, compatible with API 24 (java.util.Base64 needs API 26). */
    private fun decodeBase64(value: String): ByteArray? {
        if (value.length % 4 != 0 || value.length > MAX_PAYLOAD) return null
        val data = ByteArray(value.length / 4 * 3)
        var size = 0
        for (i in value.indices step 4) {
            val a = ALPHABET.indexOf(value[i])
            val b = ALPHABET.indexOf(value[i + 1])
            val c = ALPHABET.indexOf(value[i + 2])
            val d = ALPHABET.indexOf(value[i + 3])
            if (a < 0 || b < 0) return null
            val last = i + 4 == value.length
            data[size++] = ((a shl 2) or (b shr 4)).toByte()
            if (c < 0) {
                if (!last || value[i + 2] != '=' || value[i + 3] != '=' || (b and 15) != 0) return null
                continue
            }
            data[size++] = ((b shl 4) or (c shr 2)).toByte()
            if (d < 0) {
                if (!last || value[i + 3] != '=' || (c and 3) != 0) return null
                continue
            }
            data[size++] = ((c shl 6) or d).toByte()
        }
        return data.copyOf(size)
    }

    fun decode(encoded: String, key: String = INITIAL_PAGE_FORMAT_KEY): JSONObject? = runCatching {
        require(key.matches(Regex("[A-Za-z0-9]{32}")))
        val bytes = decodeBase64(encoded) ?: return null
        require(bytes.size > 16)
        val decoded = ByteArray(bytes.size - 16) { i ->
            (bytes[i + 16].toInt() xor bytes[i % 16].toInt() xor key[i % key.length].code).toByte()
        }
        val text = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(decoded)).toString()
        JSONObject(text)
    }.getOrNull()

    fun keys(script: String): List<String> =
        if (!script.contains("screen-payload")) emptyList()
        else keyPattern.findAll(script).map { it.groupValues[1] }.distinct().take(24).toList()

    /** Only same-origin /build/ JavaScript referenced by the exact page, no guessed endpoints. */
    fun scriptUrls(html: String, page: String): List<String> {
        val base = URL(page)
        return scriptTag.findAll(html).map { it.groupValues[1] }
            .filter { !it.contains("..") && !it.contains("//") }
            .distinct().toList()
            .sortedBy { when {
                it.substringAfterLast('/').startsWith("3109.") -> 0
                it.contains("mosque") -> 1
                else -> 2
            } }
            .take(6).map { URL(base, it).toString() }
    }
}
