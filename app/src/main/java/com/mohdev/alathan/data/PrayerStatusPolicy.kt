// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data

internal enum class PrayerTimesStatus { LOADED, SAVED, NONE }

/** The caller must first check the exact mosque and date via DatedPrayerRows. */
internal object PrayerStatusPolicy {
    const val REFRESH_AFTER_MS = 3 * 3_600_000L

    fun isFresh(fetchedAt: Long, now: Long): Boolean =
        fetchedAt > 0L && now >= fetchedAt && now - fetchedAt < REFRESH_AFTER_MS

    fun classify(hasExactToday: Boolean, stale: Boolean, fetchedAt: Long, now: Long, networkAvailable: Boolean?): PrayerTimesStatus =
        if (!hasExactToday) PrayerTimesStatus.NONE
        else if (stale || networkAvailable == false || !isFresh(fetchedAt, now)) PrayerTimesStatus.SAVED
        else PrayerTimesStatus.LOADED
}
