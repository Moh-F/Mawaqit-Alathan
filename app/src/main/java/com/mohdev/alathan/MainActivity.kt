// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan

import android.content.pm.PackageManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.mohdev.alathan.ui.AlathanRoot
import com.mohdev.alathan.ui.AppState

class MainActivity : AppCompatActivity() {
    private val isTvDevice: Boolean
        get() = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            packageManager.hasSystemFeature(PackageManager.FEATURE_TELEVISION)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tv = isTvDevice
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (tv) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            WindowInsetsControllerCompat(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())
        }
        setContent {
            if (tv) AlathanRoot()
            else Box(Modifier.fillMaxSize().safeDrawingPadding()) { AlathanRoot() }
        }
    }

    override fun onResume() {
        super.onResume()
        AppState.isForeground = true
    }

    override fun onPause() {
        AppState.isForeground = false
        super.onPause()
    }

    /** OK / Menu on TV remotes opens settings; phones use the visible settings control. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (isTvDevice) {
            val open = keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                keyCode == KeyEvent.KEYCODE_BUTTON_A
            if (open && !AppState.settingsOpen && (event?.repeatCount ?: 0) == 0) {
                AppState.settingsOpen = true
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
