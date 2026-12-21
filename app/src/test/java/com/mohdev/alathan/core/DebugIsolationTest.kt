// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.core

import com.mohdev.alathan.BuildConfig
import org.junit.Assert.*
import org.junit.Test

class DebugIsolationTest {
    @Test fun debugHasSeparateIdentityAndNoProductionControls() {
        if (BuildConfig.DEBUG) {
            assertEquals("com.mohdev.alathan.test", BuildConfig.APPLICATION_ID)
            assertTrue(BuildConfig.VERSION_NAME.endsWith("-test"))
            for (key in listOf("checkUpdates", "updateMode", "stats")) {
                assertNull(Schema.get(key))
                assertFalse(Settings.bool(key))
            }
        }
    }
}
