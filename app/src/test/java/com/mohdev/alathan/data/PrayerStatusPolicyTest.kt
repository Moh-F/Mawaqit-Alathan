// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PrayerStatusPolicyTest {
    private val now = 15 * 3_600_000L
    @Test fun noExactRowIsAlwaysUnavailable() {
        assertEquals(PrayerTimesStatus.NONE, PrayerStatusPolicy.classify(false, false, now, now, true))
        assertEquals(PrayerTimesStatus.NONE, PrayerStatusPolicy.classify(false, true, now, now, false))
    }
    @Test fun exactTodayRemainsSavedWhenDisconnectedOrRefreshFailed() {
        assertEquals(PrayerTimesStatus.SAVED, PrayerStatusPolicy.classify(true, false, now, now, false))
        assertEquals(PrayerTimesStatus.SAVED, PrayerStatusPolicy.classify(true, true, now, now, true))
    }
    @Test fun loadedRequiresARecentlyReadExactRow() {
        assertEquals(PrayerTimesStatus.LOADED, PrayerStatusPolicy.classify(true, false, now, now, true))
        assertEquals(PrayerTimesStatus.LOADED, PrayerStatusPolicy.classify(true, false, now, now, null))
        assertEquals(PrayerTimesStatus.SAVED, PrayerStatusPolicy.classify(true, false, now - PrayerStatusPolicy.REFRESH_AFTER_MS, now, true))
        assertEquals(PrayerTimesStatus.SAVED, PrayerStatusPolicy.classify(true, false, now + 1, now, true))
    }
}
