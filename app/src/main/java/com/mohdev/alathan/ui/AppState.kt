// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mohdev.alathan.core.UpdateInfo
import com.mohdev.alathan.core.Settings
import com.mohdev.alathan.core.Tri
import com.mohdev.alathan.data.DayTimes
import com.mohdev.alathan.data.PrayerFailure
import com.mohdev.alathan.data.PrayerStatusPolicy
import com.mohdev.alathan.data.PrayerTimesStatus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.mohdev.alathan.data.PrayerRepository

object AppState {
    var day by mutableStateOf<DayTimes?>(null)
    var tomorrow by mutableStateOf<DayTimes?>(null)
    var update by mutableStateOf<UpdateInfo?>(null)
    var isForeground by mutableStateOf(false)
    var settingsOpen by mutableStateOf(false)
    var showLog by mutableStateOf(false)
    var loading by mutableStateOf(false)
    internal var networkAvailable by mutableStateOf<Boolean?>(null)
        private set

    internal fun updateNetworkAvailability(available: Boolean?) {
        networkAvailable = available
        if (available == false) {
            // Preserve the exact data, but do not claim a live refresh after a disconnect.
            day = day?.copy(stale = true)
            tomorrow = tomorrow?.copy(stale = true)
        }
    }
    internal var prayerFailure by mutableStateOf<PrayerFailure?>(null)
        private set
    internal var lastAttemptMosque by mutableStateOf("")
        private set
    private val prayerMutex = Mutex()

    suspend fun refreshTimes(ctx: Context, mosque: String = Settings.str("mosqueUrl").trim()) = prayerMutex.withLock {
        if (mosque != Settings.str("mosqueUrl").trim()) return@withLock
        lastAttemptMosque = mosque
        loading = true
        prayerFailure = null
        try {
            val result = PrayerRepository.loadPair(ctx, mosque)
            if (mosque == Settings.str("mosqueUrl").trim()) {
                day = result.today?.let { if (networkAvailable == false) it.copy(stale = true) else it }
                tomorrow = result.tomorrow?.let { if (networkAvailable == false) it.copy(stale = true) else it }
                prayerFailure = result.failure
            }
        } finally { loading = false }
    }
}

/** A failed request is not always an internet failure. Never imply alternative prayer data exists. */
internal fun prayerStatusText(lang: String, mosque: String): String {
    if (mosque.isBlank()) return Tri("أدخل رابط صفحة المسجد على Mawaqit.net من الإعدادات", "Enter your mosque's Mawaqit.net page in Settings", "Moschee-Seite auf Mawaqit.net in den Einstellungen eingeben").get(lang)
    if (!PrayerRepository.validMosqueUrl(mosque)) return Tri("رابط المسجد غير صالح. يجب أن يكون HTTPS من Mawaqit.net", "Invalid mosque page. Use HTTPS on Mawaqit.net", "Ungültige Moschee-Seite. HTTPS auf Mawaqit.net verwenden").get(lang)
    val now = System.currentTimeMillis()
    val today = com.mohdev.alathan.data.DatedPrayerRows.match(AppState.day, mosque, now)
    when (PrayerStatusPolicy.classify(today != null, today?.stale ?: true, today?.fetchedAt ?: 0L, now, AppState.networkAvailable)) {
        PrayerTimesStatus.LOADED -> return Names.timesOnline.get(lang)
        PrayerTimesStatus.SAVED -> return savedTimesText(lang)
        PrayerTimesStatus.NONE -> Unit
    }
    if (AppState.networkAvailable == false) return Names.timesOfflineNone.get(lang)
    if (AppState.loading && AppState.lastAttemptMosque == mosque) return Names.loading.get(lang)
    return when (AppState.prayerFailure.takeIf { AppState.lastAttemptMosque == mosque }) {
        PrayerFailure.PAGE_FORMAT -> Tri("تعذّر قراءة تقويم صفحة المسجد", "Could not read the mosque's page calendar", "Der Kalender der Moschee-Seite konnte nicht gelesen werden")
        PrayerFailure.DATE_ROW -> Tri("لا يوجد صف مواقيت صالح لهذا التاريخ في صفحة المسجد", "No valid calendar row for this date on the mosque page", "Kein gültiger Kalendereintrag für dieses Datum auf der Moschee-Seite")
        PrayerFailure.CONNECTION -> Tri("تعذّر الاتصال بصفحة المسجد. أعد المحاولة", "Could not reach the mosque page. Try again", "Moschee-Seite nicht erreichbar. Erneut versuchen")
        else -> Tri("في انتظار مواقيت صفحة المسجد", "Waiting for mosque page times", "Warte auf Moscheezeiten")
    }.get(lang)
}

internal fun savedTimesText(lang: String): String =
    (if (AppState.networkAvailable == false) Names.timesOfflineSaved else Names.timesSaved).get(lang)
