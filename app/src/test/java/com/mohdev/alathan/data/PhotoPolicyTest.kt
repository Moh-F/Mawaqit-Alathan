// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress

class PhotoPolicyTest {
    @Test fun customLinksRequirePublicHttpsHostSyntaxAndHaveABoundedList() {
        val a = "https://images.example.com/photo.jpg?x=1,2"
        val b = "https://cdn.example.com/second.png"
        assertEquals(listOf(a, b), PhotoPolicy.links("$a $b $a"))
        assertNull(PhotoPolicy.links("http://images.example.com/1.jpg"))
        assertNull(PhotoPolicy.links("https://127.0.0.1/image.jpg"))
        assertNull(PhotoPolicy.links("https://printer.local/photo.jpg"))
        assertNull(PhotoPolicy.links("https://user:pass@images.example.com/photo.jpg"))
        assertNull(PhotoPolicy.links("https://images.example.com:8080/photo.jpg"))
        assertNull(PhotoPolicy.links((1..11).joinToString(" ") { "https://images.example.com/$it.jpg" }))
        assertNull(PhotoPolicy.links("https://images.example.com/ok.jpg invalid"))
        assertNotEquals(PhotoPolicy.sourceKey("links", listOf(a)), PhotoPolicy.sourceKey("links", listOf(b)))
        assertNotEquals(PhotoPolicy.sourceKey("nature", emptyList()), PhotoPolicy.sourceKey("islamic", emptyList()))
    }

    private fun ip(a: Int, b: Int, c: Int, d: Int) = InetAddress.getByAddress(byteArrayOf(a.toByte(), b.toByte(), c.toByte(), d.toByte()))

    @Test fun rejectsLocalPrivateAndSpecialUseDnsResults() {
        assertFalse(PhotoPolicy.publicAddress(ip(127, 0, 0, 1)))
        assertFalse(PhotoPolicy.publicAddress(ip(192, 168, 1, 1)))
        assertFalse(PhotoPolicy.publicAddress(ip(10, 0, 0, 1)))
        assertFalse(PhotoPolicy.publicAddress(ip(172, 16, 0, 1)))
        assertFalse(PhotoPolicy.publicAddress(ip(100, 64, 0, 1)))
        assertFalse(PhotoPolicy.publicAddress(ip(169, 254, 169, 254)))
        assertFalse(PhotoPolicy.publicAddress(ip(224, 0, 0, 1)))
        assertFalse(PhotoPolicy.publicAddress(InetAddress.getByAddress(ByteArray(16).apply { this[0] = 0xfc.toByte(); this[15] = 1 })))
        assertTrue(PhotoPolicy.publicAddress(ip(8, 8, 8, 8)))
    }

    private fun meta(name: String, creator: String = "Photographer", licenseUrl: String = "https://creativecommons.org/licenses/by-sa/4.0/") = JSONObject()
        .put("Artist", JSONObject().put("value", creator))
        .put("LicenseShortName", JSONObject().put("value", name))
        .put("LicenseUrl", JSONObject().put("value", licenseUrl))
        .put("ObjectName", JSONObject().put("value", "Test photo"))

    private fun page(license: String = "CC BY-SA 4.0", creator: String = "Photographer",
                     thumb: String = "https://upload.wikimedia.org/wikipedia/commons/thumb/a/a1/Test.jpg/1920px-Test.jpg",
                     w: Int = 4000, h: Int = 2500, mime: String = "image/jpeg",
                     licenseUrl: String = "https://creativecommons.org/licenses/by-sa/4.0/") =
        JSONObject().put("title", "File:Test.jpg").put("imageinfo", JSONArray().put(JSONObject()
            .put("width", w).put("height", h).put("mime", mime)
            .put("thumburl", thumb).put("descriptionurl", "https://commons.wikimedia.org/wiki/File:Test.jpg")
            .put("extmetadata", meta(license, creator, licenseUrl))))

    @Test fun commonsOnlyAcceptsLicensedLandscapeThumbnailsAndAttribution() {
        val pages = JSONObject().put("1", page())
            .put("2", page(license = "All rights reserved"))
            .put("3", page(creator = ""))
            .put("4", page(thumb = "https://images.example.com/other.jpg"))
            .put("5", page(w = 1000, h = 2000))
            .put("6", page(mime = "image/svg+xml"))
            .put("7", page(licenseUrl = "https://other.example.com/license"))
        val result = PhotoPolicy.wikiCandidates(JSONObject().put("query", JSONObject().put("pages", pages))) { it }
        assertEquals(1, result.size)
        assertEquals("Photographer", result.single().credit.artist)
        assertEquals("CC BY-SA 4.0", result.single().credit.license)
        assertTrue(PhotoPolicy.validWikiCredit(result.single().credit))
        assertFalse(PhotoPolicy.validWikiCredit(result.single().credit.copy(bundled = true)))
        assertEquals(1, PhotoPolicy.sampleSize(1672, 941))
        assertFalse(PhotoPolicy.validWikiCredit(result.single().credit.copy(licenseUrl = "https://creativecommons.org/licenses/by/4.0/")))
        assertFalse(PhotoPolicy.validWikiCredit(result.single().credit.copy(sourceUrl = "https://commons.wikimedia.org/wiki/Other")))
    }

    @Test fun commonsVersionTwoAndCanonicalLinksAreAccepted() {
        val p = page(license = "CC\u00a0BY-SA\u202f4.0", thumb = "//upload.wikimedia.org/wikipedia/commons/thumb/a/a1/Test.jpg/1280px-Test.jpg",
            licenseUrl = "http://creativecommons.org/licenses/by-sa/4.0/")
            .put("ns", 6).put("title", "File:Test lake.jpg")
        p.getJSONArray("imageinfo").getJSONObject(0).remove("descriptionurl")
        val result = PhotoPolicy.inspectWikiCandidates(JSONObject().put("query", JSONObject().put("pages", JSONArray().put(p)))) { it }
        assertEquals(1, result.pages)
        assertTrue(result.rejected.isEmpty())
        val candidate = result.candidates.single()
        assertEquals("https://commons.wikimedia.org/wiki/File:Test_lake.jpg", candidate.credit.sourceUrl)
        assertEquals("CC BY-SA 4.0", candidate.credit.license)
        assertTrue(candidate.imageUrl.startsWith("https://upload.wikimedia.org/"))
        assertTrue(PhotoPolicy.validWikiCredit(candidate.credit))
    }

    @Test fun missingThumbnailUsesOnlyBoundedTrustedOriginalAndCountsRejections() {
        fun original(size: Long, url: String): JSONObject = page(thumb = "").apply {
            getJSONArray("imageinfo").getJSONObject(0).put("size", size).put("url", url)
        }
        val url = "https://upload.wikimedia.org/wikipedia/commons/a/a1/Test.jpg"
        val pages = JSONArray().put(original(1_000_000L, url))
            .put(original(PhotoPolicy.MAX_IMAGE_BYTES.toLong() + 1, url))
            .put(original(1_000_000L, "https://example.com/image.jpg"))
            .put(page(w = 1000, h = 2000))
            .put(page(creator = ""))
            .put(JSONObject().put("title", "File:Missing.jpg"))
        val result = PhotoPolicy.inspectWikiCandidates(JSONObject().put("query", JSONObject().put("pages", pages))) { it }
        assertEquals(6, result.pages)
        assertEquals(url, result.candidates.single().imageUrl)
        assertEquals(mapOf("image-url" to 2, "dimensions" to 1, "license-or-credit" to 1, "imageinfo" to 1), result.rejected)
        assertTrue(result.summary().contains("pages=6 eligible=1"))
    }

    @Test fun capturedCommonsResponsesAcceptNewThumbnailDomainWithRealCredits() {
        // Trimmed metadata captured by Moh from two live queries on 2026-12-21.
        // No network access or Android HTML implementation is required for this regression.
        for ((file, count) in listOf("commons-search-2026-12-21.json" to 10, "commons-title-2026-12-21.json" to 1)) {
            val json = javaClass.getResourceAsStream("/$file")!!.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
            val result = PhotoPolicy.inspectWikiCandidates(json) { it.replace(Regex("<[^>]+>"), "") }
            assertEquals(result.summary(), count, result.pages)
            assertEquals(result.summary(), count, result.candidates.size)
            assertTrue(result.rejected.isEmpty())
            for (candidate in result.candidates) {
                val host = PhotoPolicy.httpsUri(candidate.imageUrl)?.host
                assertEquals("thumb.wikimedia.org", host)
                assertTrue(host != null && host in PhotoPolicy.WIKI_IMAGE_HOSTS)
                assertTrue(PhotoPolicy.validWikiCredit(candidate.credit))
            }
        }
    }

    @Test fun onlyExactWikimediaImageHostsAreAllowed() {
        val pages = JSONArray()
            .put(page(thumb = "https://thumb.wikimedia.org/wikipedia/commons/thumb/a/a1/Test.jpg/1280px-Test.jpg"))
            .put(page(thumb = "https://thumb.wikimedia.org.example.com/Test.jpg"))
            .put(page(thumb = "https://commons.wikimedia.org/Test.jpg"))
            .put(page(thumb = "https://thumb.wikimedia.org@evil.example.com/Test.jpg"))
        val result = PhotoPolicy.inspectWikiCandidates(JSONObject().put("query", JSONObject().put("pages", pages))) { it }
        assertEquals(1, result.candidates.size)
        assertEquals(mapOf("image-url" to 3), result.rejected)
        assertEquals(setOf("upload.wikimedia.org", "thumb.wikimedia.org"), PhotoPolicy.WIKI_IMAGE_HOSTS)
    }

    @Test fun sampleSizeBoundsLargePhotosAndRejectsUnreasonableDimensions() {
        assertEquals(1, PhotoPolicy.sampleSize(1920, 1080))
        assertEquals(2, PhotoPolicy.sampleSize(4000, 2500))
        assertEquals(4, PhotoPolicy.sampleSize(8000, 6000))
        assertNull(PhotoPolicy.sampleSize(0, 1080))
        assertNull(PhotoPolicy.sampleSize(20_001, 100))
        assertNull(PhotoPolicy.sampleSize(10_000, 10_000))
    }
}
