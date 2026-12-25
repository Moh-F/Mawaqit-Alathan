// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan

import android.app.Application
import com.mohdev.alathan.core.AppLog
import com.mohdev.alathan.core.Backup
import com.mohdev.alathan.core.ExitReports
import com.mohdev.alathan.core.Settings
import com.mohdev.alathan.core.SilentUpdate
import com.mohdev.alathan.core.Stats

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        Settings.init(this)
        Settings.syncFromSystem()
        Backup.init(this)
        Stats.init(this)   // on the main thread and before ExitReports: see there
        SilentUpdate.init(this)
        ExitReports.start(this, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, AppLog.exits)
    }
}
