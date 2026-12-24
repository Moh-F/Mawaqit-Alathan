// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SamePageTest {
    private val own = "https://mawaqit.net/ar/my-mosque"

    @Test
    fun theSameMosqueIsAccepted() {
        assertTrue(PrayerRepository.samePage(own, "https://mawaqit.net/ar/m/my-mosque"))
        assertTrue(PrayerRepository.samePage(own, "https://www.mawaqit.net/en/my-mosque/?x=1"))
    }

    @Test
    fun anotherMosqueOrSiteIsRefused() {
        assertFalse(PrayerRepository.samePage(own, "https://mawaqit.net/ar/other-mosque"))
        assertFalse(PrayerRepository.samePage(own, "https://example.org/ar/my-mosque"))
        assertFalse(PrayerRepository.samePage(own, "http://mawaqit.net/ar/my-mosque"))
        assertFalse(PrayerRepository.samePage(own, "https://mawaqit.net/ar/"))
        assertFalse(PrayerRepository.samePage("https://mawaqit.net/", "https://mawaqit.net/"))
    }
}
