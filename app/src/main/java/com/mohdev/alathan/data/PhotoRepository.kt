// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.text.Html
import android.util.AtomicFile
import com.mohdev.alathan.BuildConfig
import com.mohdev.alathan.core.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.coroutineContext

internal data class PhotoFrame(val bitmap: Bitmap, val candidate: PhotoCandidate, val fetchedAt: Long)
internal class PhotoRateLimit(val waitMs: Long) : Exception()
internal class PhotoFetchError(val reason: String) : Exception()
internal fun photoFailureCode(error: Exception): String = when (error) {
    is PhotoFetchError -> error.reason
    is PhotoRateLimit -> "rate-limited"
    is java.net.UnknownHostException -> "DNS"
    is java.net.SocketTimeoutException -> "timeout"
    is javax.net.ssl.SSLException -> "TLS"
    else -> error.javaClass.simpleName
}

/** Optional image-only source. Never reads mosque settings, location, or prayer data. */
internal object PhotoRepository {
    private const val CACHE_FILE = "board_photo_v1.bin"
    private const val META_LIMIT = 32_768
    private val cacheLock = Any()
    private val downloadMutex = Mutex()
    private const val RETRY_MS = 120_000L
    private val ua = "MawaqitAlathan/${BuildConfig.VERSION_NAME} (https://github.com/Moh-F/Mawaqit-Alathan)"

    fun key(source: String, links: List<String>) = PhotoPolicy.sourceKey(source, links)

    /** Original AI-generated, explicitly labelled illustrations, not photographs of real places.
     * They are packaged offline and never enter the Commons or personal-URL cache.
     */
    suspend fun bundled(ctx: Context, source: String): PhotoFrame? = withContext(Dispatchers.IO) {
        if (source !in setOf("nature", "islamic")) return@withContext null
        runCatching {
            val path = "board_backgrounds/$source.png"
            val bytes = ctx.assets.open(path).use { it.readBytes() }
            require(bytes.size in 1..PhotoPolicy.MAX_IMAGE_BYTES)
            PhotoFrame(decode(bytes), PhotoCandidate("asset://$path",
                PhotoCredit(title = if (source == "nature") "Twilight lake" else "Fictional mosque at twilight",
                    artist = "Mawaqit Alathan", bundled = true)), 0L)
        }.onFailure { AppLog.w("photo", "Bundled artwork unavailable: " + it.javaClass.simpleName) }.getOrNull()
    }

    suspend fun cached(ctx: Context, key: String): PhotoFrame? = withContext(Dispatchers.IO) {
        runCatching {
            val stored = synchronized(cacheLock) {
                AtomicFile(File(ctx.cacheDir, CACHE_FILE)).openRead().use { stream ->
                    val input = DataInputStream(stream)
                    val metaSize = input.readInt()
                    require(metaSize in 1..META_LIMIT)
                    val meta = ByteArray(metaSize).also { input.readFully(it) }
                    val json = JSONObject(String(meta, Charsets.UTF_8))
                    require(json.getString("key") == key)
                    val size = input.readInt()
                    require(size in 1..PhotoPolicy.MAX_IMAGE_BYTES)
                    val bytes = ByteArray(size).also { input.readFully(it) }
                    json to bytes
                }
            }
            val (json, bytes) = stored
            val c = json.getJSONObject("credit")
            val credit = PhotoCredit(c.getString("title"), c.optString("artist"), c.optString("license"),
                c.optString("sourceUrl"), c.optString("licenseUrl"), c.optString("attribution"),
                c.optString("extraCredit"), c.optString("customHost"))
            val candidate = PhotoCandidate(json.getString("imageUrl"), credit)
            val host = PhotoPolicy.httpsUri(candidate.imageUrl)?.host ?: error("cache host")
            require(if (credit.isCustom) host.equals(credit.customHost, true)
                else host.lowercase(Locale.ROOT) in PhotoPolicy.WIKI_IMAGE_HOSTS && PhotoPolicy.validWikiCredit(credit))
            val fetchedAt = json.getLong("fetchedAt")
            require(fetchedAt > 0L)
            PhotoFrame(decode(bytes), candidate, fetchedAt)
        }.getOrNull()
    }

    suspend fun next(ctx: Context, source: String, links: List<String>, previous: String?): PhotoFrame = downloadMutex.withLock {
        withContext(Dispatchers.IO) {
            val candidates = if (source == "links") {
                val alternatives = links.filterNot { it == previous }.ifEmpty { links }
                alternatives.shuffled().map { link ->
                    val host = PhotoPolicy.httpsUri(link)?.host ?: error("invalid link")
                    PhotoCandidate(link, PhotoCredit(title = "", customHost = host))
                }
            } else wikiChoices(source, previous)
            val allowed = if (source == "links") null else PhotoPolicy.WIKI_IMAGE_HOSTS
            var failure: Exception? = null
            for (candidate in candidates.take(3)) {
                try {
                    val bytes = read(candidate.imageUrl, PhotoPolicy.MAX_IMAGE_BYTES, allowed, true)
                    coroutineContext.ensureActive()
                    val frame = PhotoFrame(decode(bytes), candidate, System.currentTimeMillis())
                    coroutineContext.ensureActive()
                    runCatching { save(ctx, key(source, links), frame, bytes) }
                    AppLog.i("photo", "Image ready: ${if (source == "links") "personal" else "Commons/$source"} ${frame.bitmap.width}x${frame.bitmap.height}")
                    return@withContext frame
                } catch (e: CancellationException) { throw e }
                catch (e: PhotoRateLimit) { throw e }
                catch (e: Exception) {
                    // Do not log personal URLs or the provider's raw response.
                    failure = e
                    AppLog.w("photo", "Image candidate failed: ${photoFailureCode(e)}")
                }
            }
            throw PhotoFetchError(failure?.let { photoFailureCode(it) } ?: "no-downloadable-photos")
        }
    }

    private suspend fun wikiChoices(source: String, previous: String?): List<PhotoCandidate> {
        val search = when (source) {
            "nature" -> "landscape"
            "islamic" -> "mosque"
            else -> error("unknown source")
        }
        // Curated, source-reviewed Commons files (see docs/DEVICE_TEST.md).
        // Query live metadata for every file: never hard-code license claims or bypass attribution.
        val curated = if (source == "nature") listOf(
            "File:Mesmerizing Highland Landscape.jpg",
            "File:Landscape Lake.jpg",
            "File:Lake landscape picture.jpg",
        ) else listOf(
            "File:Sunset in Eminonu.jpg",
            "File:Ilyasi mosque Abbottabad.jpg",
            "File:Masjid e Nabawi Courtyard Umbrellas.jpg",
            "File:Courtyard of the Selimiye Mosque 3154.jpg",
        )
        val exact = "titles=" + URLEncoder.encode(curated.joinToString("|"), "UTF-8")
        val category = if (source == "nature") "Featured pictures of landscapes" else "Featured pictures of mosques"
        val encCategory = URLEncoder.encode("Category:$category", "UTF-8")
        val discovery = listOf(
            "category" to "generator=categorymembers&gcmtitle=$encCategory&gcmnamespace=6&gcmtype=file&gcmlimit=12",
            "search" to "generator=search&gsrnamespace=6&gsrlimit=12&gsrsearch=${URLEncoder.encode("filetype:bitmap $search", "UTF-8")}",
        )
        // A new installation (or local artwork) tries the verified seed set first.
        // On later rotations allow discovery, and always fall back to the seed set.
        val first = previous == null || previous.startsWith("asset://")
        val queries = if (first) listOf("curated" to exact) + discovery else discovery + ("curated" to exact)
        var reason = "no-eligible-licensed-photos"
        var repeatCandidate: List<PhotoCandidate> = emptyList()
        for ((kind, query) in queries) {
            try {
                val url = "https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2&$query" +
                    "&prop=imageinfo&iiprop=url%7Csize%7Cmime%7Cextmetadata&iiurlwidth=1280&iiextmetadatalanguage=en" +
                    "&iiextmetadatafilter=Artist%7CLicenseShortName%7CLicenseUrl%7CAttribution%7CCredit%7CObjectName"
                val json = JSONObject(String(read(url, PhotoPolicy.MAX_JSON_BYTES, setOf("commons.wikimedia.org"), false), Charsets.UTF_8))
                if (json.has("error")) throw PhotoFetchError("commons-api-error")
                val result = PhotoPolicy.inspectWikiCandidates(json) { html -> Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString() }
                AppLog.i("photo", "Commons $source/$kind: ${result.summary()}")
                val fresh = result.candidates.filterNot { it.imageUrl == previous }
                if (fresh.isNotEmpty()) return fresh.shuffled()
                if (result.candidates.isNotEmpty()) repeatCandidate = result.candidates
                if (result.pages == 0) reason = "commons-empty-result"
                else if (result.candidates.isEmpty()) reason = "commons-rejected-" + (result.rejected.maxByOrNull { it.value }?.key ?: "unknown")
            } catch (e: CancellationException) { throw e }
            catch (e: PhotoRateLimit) { throw e }
            catch (e: Exception) {
                reason = photoFailureCode(e)
                AppLog.w("photo", "Commons $source/$kind query failed: $reason")
            }
        }
        if (repeatCandidate.isNotEmpty()) return repeatCandidate
        throw PhotoFetchError(reason)
    }

    /** TLS verification remains Android's default. No credentials, cross-protocol redirects or LAN addresses. */
    private suspend fun read(raw: String, limit: Int, allowedHosts: Set<String>?, image: Boolean): ByteArray {
        var current = raw
        val deadline = SystemClock.elapsedRealtime() + 25_000L
        repeat(3) {
            coroutineContext.ensureActive()
            check(SystemClock.elapsedRealtime() < deadline)
            val uri = PhotoPolicy.httpsUri(current) ?: error("invalid URL")
            val host = uri.host.lowercase(Locale.ROOT)
            require(allowedHosts == null || host in allowedHosts)
            val addresses = InetAddress.getAllByName(host)
            require(addresses.isNotEmpty() && addresses.all { PhotoPolicy.publicAddress(it) })
            val c = uri.toURL().openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 8000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", ua)
            c.setRequestProperty("Accept", if (image) "image/jpeg,image/png,image/webp,image/*;q=0.8" else "application/json")
            try {
                val status = c.responseCode
                if (status == 429 || status == 503) {
                    AppLog.w("photo", "Provider HTTP $status; retry delayed")
                    throw PhotoRateLimit(retryWait(c.getHeaderField("Retry-After")))
                }
                if (status in setOf(301, 302, 303, 307, 308)) {
                    val location = c.getHeaderField("Location") ?: error("redirect")
                    current = uri.resolve(location).toString()
                    return@repeat
                }
                if (status != 200) {
                    AppLog.w("photo", "Provider HTTP $status (${if (image) "image" else "metadata"})")
                    throw PhotoFetchError("HTTP-$status")
                }
                val type = c.contentType.orEmpty().substringBefore(';').trim().lowercase(Locale.ROOT)
                if (!(if (image) type.startsWith("image/") || type == "application/octet-stream" else type in setOf("application/json", "text/json"))) throw PhotoFetchError("unexpected-content-type")
                val declared = c.contentLengthLong
                require(declared <= limit)
                val out = ByteArrayOutputStream()
                c.inputStream.use { input ->
                    val buffer = ByteArray(16_384)
                    while (true) {
                        coroutineContext.ensureActive()
                        check(SystemClock.elapsedRealtime() < deadline)
                        val n = input.read(buffer)
                        if (n < 0) break
                        check(out.size() + n <= limit)
                        out.write(buffer, 0, n)
                    }
                }
                return out.toByteArray().also { check(it.isNotEmpty()) }
            } finally { c.disconnect() }
        }
        error("too many redirects")
    }

    private fun retryWait(header: String?): Long {
        val h = header?.trim().orEmpty()
        h.toLongOrNull()?.takeIf { it >= 0L }?.let { return maxOf(RETRY_MS, it.coerceAtMost(Long.MAX_VALUE / 1000) * 1000L) }
        val date = runCatching {
            SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("GMT")
            }.parse(h)?.time
        }.getOrNull()
        return maxOf(RETRY_MS, date?.minus(System.currentTimeMillis()) ?: 600_000L)
    }

    private fun decode(bytes: ByteArray): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val sample = PhotoPolicy.sampleSize(bounds.outWidth, bounds.outHeight) ?: error("invalid image dimensions")
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        val bitmap = try { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: error("not a raster image") }
        catch (e: OutOfMemoryError) { throw IllegalStateException("photo memory budget", e) }
        if (bitmap.width > PhotoPolicy.MAX_EDGE || bitmap.height > PhotoPolicy.MAX_EDGE ||
            bitmap.width.toLong() * bitmap.height > PhotoPolicy.MAX_DECODE_PIXELS) {
            bitmap.recycle()
            error("image exceeds display budget")
        }
        return bitmap
    }

    private fun save(ctx: Context, key: String, frame: PhotoFrame, bytes: ByteArray) {
        val c = frame.candidate.credit
        val metadata = JSONObject().put("key", key).put("imageUrl", frame.candidate.imageUrl)
            .put("fetchedAt", frame.fetchedAt).put("credit", JSONObject()
                .put("title", c.title).put("artist", c.artist).put("license", c.license)
                .put("sourceUrl", c.sourceUrl).put("licenseUrl", c.licenseUrl).put("attribution", c.attribution)
                .put("extraCredit", c.extraCredit).put("customHost", c.customHost)).toString().toByteArray(Charsets.UTF_8)
        require(metadata.size in 1..META_LIMIT && bytes.size in 1..PhotoPolicy.MAX_IMAGE_BYTES)
        synchronized(cacheLock) {
            val file = AtomicFile(File(ctx.cacheDir, CACHE_FILE))
            val stream = file.startWrite()
            try {
                val out = DataOutputStream(stream)
                out.writeInt(metadata.size)
                out.write(metadata)
                out.writeInt(bytes.size)
                out.write(bytes)
                out.flush()
                file.finishWrite(stream)
            } catch (e: Exception) {
                file.failWrite(stream)
                throw e
            }
        }
    }
}
