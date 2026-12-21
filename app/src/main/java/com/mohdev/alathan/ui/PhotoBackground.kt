// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohdev.alathan.core.Settings
import com.mohdev.alathan.core.AppLog
import com.mohdev.alathan.core.Tri
import com.mohdev.alathan.data.PhotoCredit
import com.mohdev.alathan.data.PhotoFrame
import com.mohdev.alathan.data.PhotoPolicy
import com.mohdev.alathan.data.PhotoRateLimit
import com.mohdev.alathan.data.PhotoRepository
import com.mohdev.alathan.data.photoFailureCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

internal enum class PhotoStatus { OFF, WAITING, LOADING, READY, LOCAL_ARTWORK, OFFLINE, INVALID_LINKS }

internal object PhotoPanelState {
    var status by mutableStateOf(PhotoStatus.OFF)
    var credit by mutableStateOf<PhotoCredit?>(null)
    var failureCode by mutableStateOf("")
    var refresh by mutableLongStateOf(0L)
        private set
    fun requestRefresh() { refresh++ }
}

internal fun photoStatusText(status: PhotoStatus, lang: String): String = when (status) {
    PhotoStatus.OFF -> Tri("متوقفة", "Off", "Aus")
    PhotoStatus.WAITING -> Tri("أغلق الإعدادات لتحديث الصورة", "Close settings to update the photo", "Einstellungen schließen, um das Bild zu aktualisieren")
    PhotoStatus.LOADING -> Tri("جارٍ تحميل الصورة…", "Loading photo…", "Bild wird geladen…")
    PhotoStatus.READY -> Tri("الصورة جاهزة", "Photo ready", "Bild verfügbar")
    PhotoStatus.LOCAL_ARTWORK -> Tri("تُعرض خلفية فنية محلية؛ الصور المباشرة لم تتوفر بعد", "Showing local artwork; live photos not available yet", "Lokales Hintergrundbild; Online-Fotos noch nicht verfügbar")
    PhotoStatus.OFFLINE -> Tri("تعذّر تحديث الصورة؛ تُستخدم آخر صورة أو الخلفية الأصلية", "Photo update unavailable; using the last photo or original background", "Bildaktualisierung fehlgeschlagen; letztes Bild oder Originalhintergrund")
    PhotoStatus.INVALID_LINKS -> Tri("تحقّق من روابط HTTPS العامة (حتى 10)", "Check public HTTPS image links (up to 10)", "Öffentliche HTTPS-Bildlinks prüfen (max. 10)")
}.get(lang)

/** The photo switch never affects prayer loading; requests run only on the visible board. */
@Composable
internal fun rememberBoardPhoto(): PhotoFrame? {
    val context = LocalContext.current
    val enabled = Settings.bool("photoEnabled")
    val source = Settings.str("photoSource")
    val rawLinks = Settings.str("photoLinks")
    val links = remember(source, rawLinks) { if (source == "links") PhotoPolicy.links(rawLinks) else emptyList() }
    val key = remember(source, links) { links?.let { PhotoRepository.key(source, it) } }
    val minutes = Settings.int("photoMinutes").coerceIn(5, 720)
    val foreground = AppState.isForeground
    val settingsOpen = AppState.settingsOpen
    val refresh = PhotoPanelState.refresh
    var handledRefresh by remember { mutableLongStateOf(refresh) }
    var frame by remember(enabled, key) { mutableStateOf<PhotoFrame?>(null) }
    var retryAt by remember(enabled, key) { mutableLongStateOf(0L) }
    // A provider Retry-After also applies when the user requests a new photo manually.
    var rateUntil by remember { mutableLongStateOf(0L) }

    LaunchedEffect(enabled, key) { PhotoPanelState.failureCode = "" }
    SideEffect { PhotoPanelState.credit = frame?.candidate?.credit.takeIf { enabled } }

    LaunchedEffect(enabled, key, rawLinks.takeIf { source == "links" }, minutes, refresh, foreground, settingsOpen) {
        if (!enabled) {
            PhotoPanelState.status = PhotoStatus.OFF
            PhotoPanelState.failureCode = ""
            return@LaunchedEffect
        }
        if (key == null || links == null) {
            PhotoPanelState.status = PhotoStatus.INVALID_LINKS
            PhotoPanelState.failureCode = ""
            return@LaunchedEffect
        }
        if (!foreground) return@LaunchedEffect
        if (frame == null) {
            PhotoPanelState.status = PhotoStatus.LOADING
            frame = PhotoRepository.cached(context, key) ?: PhotoRepository.bundled(context, source)
            if (frame != null) PhotoPanelState.status = if (frame?.candidate?.credit?.bundled == true) PhotoStatus.LOCAL_ARTWORK else PhotoStatus.READY
        }
        // Do not request partially typed personal URLs. The explicit refresh action can
        // preview a complete valid link while the panel is open.
        if (source == "links" && settingsOpen && refresh == handledRefresh) {
            if (frame == null) PhotoPanelState.status = PhotoStatus.WAITING
            return@LaunchedEffect
        }

        while (true) {
            if (!AppState.isForeground || !Settings.bool("photoEnabled") ||
                Settings.str("photoSource") != source || (source == "links" && Settings.str("photoLinks") != rawLinks)) return@LaunchedEffect
            val now = System.currentTimeMillis()
            val manual = refresh != handledRefresh
            val last = frame?.takeUnless { it.candidate.credit.bundled }?.fetchedAt?.takeIf { it <= now }
            val due = if (manual) now else if (retryAt > 0L) retryAt else last?.plus(minutes * 60_000L) ?: now
            val nextAt = maxOf(due, rateUntil)
            if (nextAt > now) {
                delay(minOf(nextAt - now, 60_000L))
                continue
            }
            handledRefresh = refresh
            PhotoPanelState.status = if (frame?.candidate?.credit?.bundled == true) PhotoStatus.LOCAL_ARTWORK else PhotoStatus.LOADING
            try {
                frame = PhotoRepository.next(context, source, links, frame?.candidate?.imageUrl)
                retryAt = 0L
                rateUntil = 0L
                PhotoPanelState.failureCode = ""
                PhotoPanelState.status = PhotoStatus.READY
            } catch (e: CancellationException) {
                throw e
            } catch (e: PhotoRateLimit) {
                val current = System.currentTimeMillis()
                rateUntil = current + e.waitMs.coerceAtMost(Long.MAX_VALUE - current)
                retryAt = rateUntil
                PhotoPanelState.failureCode = photoFailureCode(e)
                PhotoPanelState.status = if (frame?.candidate?.credit?.bundled == true) PhotoStatus.LOCAL_ARTWORK else PhotoStatus.OFFLINE
            } catch (e: Exception) {
                PhotoPanelState.failureCode = photoFailureCode(e)
                AppLog.w("photo", "Photo unavailable: ${PhotoPanelState.failureCode}")
                retryAt = System.currentTimeMillis() + 120_000L
                PhotoPanelState.status = if (frame?.candidate?.credit?.bundled == true) PhotoStatus.LOCAL_ARTWORK else PhotoStatus.OFFLINE
            }
            if (source == "links" && settingsOpen) return@LaunchedEffect
        }
    }
    return frame.takeIf { enabled && key != null }
}

/** Keep very dark user text readable against photo mode's dark overlay, without changing settings. */
internal val LocalBoardPhoto = staticCompositionLocalOf { false }

@Composable
internal fun boardTextColor(key: String): Color {
    val color = Settings.color(key)
    if (!LocalBoardPhoto.current || color.luminance() >= .40f) return color
    return when (key) {
        "accentColor" -> Color(0xFFF4C95D)
        "mutedColor", "passedColor" -> Color(0xFFCADBD3)
        else -> Color.White
    }
}

@Composable
internal fun BoardPhoto(frame: PhotoFrame, modifier: Modifier = Modifier) {
    val image = remember(frame.bitmap) { frame.bitmap.asImageBitmap() }
    val dim = Settings.int("photoDim").coerceIn(35, 85) / 100f
    Box(modifier) {
        Image(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        // The edges carry small text and prayer tiles: retain a stronger readability scrim there.
        val edge = maxOf(.65f, dim)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
            Color.Black.copy(alpha = edge), Color.Black.copy(alpha = dim), Color.Black.copy(alpha = edge),
        ))))
    }
}

@Composable
internal fun PhotoCreditBar(credit: PhotoCredit, lang: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = if (credit.bundled) Tri("خلفية محلية · مولّدة بالذكاء الاصطناعي", "Local AI-generated artwork", "Lokales KI-generiertes Bild").get(lang)
        else if (credit.isCustom) Tri("صورة خاصة", "Personal image", "Eigenes Bild").get(lang)
        else listOf("Wikimedia Commons", credit.artist.ifBlank { credit.attribution }, credit.license).filter { it.isNotBlank() }.joinToString(" · ")
    Text(label, color = Color.White.copy(alpha = .80f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.background(Color.Black.copy(alpha = .30f), RoundedCornerShape(4.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 3.dp))
}

@Composable
internal fun PhotoCreditDialog(credit: PhotoCredit, lang: String, onDismiss: () -> Unit) {
    fun tr(ar: String, en: String, de: String) = Tri(ar, en, de).get(lang)
    val handler = LocalUriHandler.current
    var linkError by remember { mutableStateOf(false) }
    fun open(url: String) {
        linkError = runCatching { handler.openUri(url) }.isFailure
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("معلومات الصورة", "Photo information", "Bildinformationen")) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (credit.bundled) {
                    Text(tr("خلفية فنية محلية مولّدة بالذكاء الاصطناعي ضمن التطبيق.", "AI-generated artwork bundled with the app.", "KI-generiertes Bild, in der App enthalten."))
                    Text(tr("ليست صورة فوتوغرافية لموقع أو مسجد حقيقي، ولا تأتي من Wikimedia Commons.", "Not a photograph of a real place or mosque, and not sourced from Wikimedia Commons.", "Kein Foto eines echten Ortes oder einer Moschee und nicht von Wikimedia Commons."))
                } else if (credit.isCustom) {
                    Text(tr("رابط صورة خاصة", "Personal image link", "Eigener Bildlink"))
                    Text(credit.customHost)
                    Text(tr("تأكد من حقك في استخدام الصورة.", "Use only images you have permission to use.", "Nur Bilder verwenden, für die eine Nutzungserlaubnis vorliegt."))
                } else {
                    Text(credit.title)
                    if (credit.artist.isNotBlank()) Text(tr("المؤلف", "Creator", "Urheber") + ": " + credit.artist)
                    if (credit.attribution.isNotBlank() && credit.attribution != credit.artist) Text(credit.attribution)
                    if (credit.extraCredit.isNotBlank() && credit.extraCredit != credit.artist) Text(credit.extraCredit)
                    Text(credit.license)
                    Text(tr("عُرضت الصورة مع اقتصاص وتعتيم لتلائم الشاشة.", "Displayed with cropping and darkening to fit the screen.", "Für die Anzeige zugeschnitten und abgedunkelt."))
                    SelectionContainer {
                        Column {
                            Text(credit.sourceUrl, fontSize = 12.sp)
                            Text(credit.licenseUrl, fontSize = 12.sp)
                        }
                    }
                    Row {
                        TextButton(onClick = { open(credit.sourceUrl) }) { Text(tr("المصدر", "Source", "Quelle")) }
                        TextButton(onClick = { open(credit.licenseUrl) }) { Text(tr("الترخيص", "License", "Lizenz")) }
                    }
                    if (linkError) Text(tr("لا يوجد متصفح متاح؛ الروابط ظاهرة أعلاه.", "No browser available; links are shown above.", "Kein Browser verfügbar; Links stehen oben."))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("إغلاق", "Close", "Schließen")) } },
    )
}
