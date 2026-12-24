// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.core

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mohdev.alathan.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Encrypted settings backup (docs/BACKUP-SYSTEM.md): what goes in, the backup code, the daily copy and the way back.
 * Shared file: change it in App-Template, then run scripts/sync-backup.py. The app sets [exclude] in Application.onCreate.
 */
object Backup {
    /** File name and owner of the backup; stays the same for ever, also when the app gets another name. */
    val APP = BuildConfig.GITHUB_REPO.lowercase(java.util.Locale.ROOT)

    enum class Restored { OK, BAD_CODE, BAD_FILE, OTHER_APP }

    /** Settings that belong to this device only: neither saved nor restored. */
    var exclude: Set<String> = setOf("lanServer")

    private lateinit var prefs: SharedPreferences

    /** Empty until the user creates or enters one. Kept on the device so that the daily copy can be written. */
    var code by mutableStateOf("")
        private set
    var lastAt by mutableLongStateOf(0L)
        private set
    var lastPlace by mutableStateOf("")
        private set

    /** The system file picker is open for a restore: an app that locks itself in the background waits for the answer. */
    @Volatile var picking = false

    fun init(ctx: Context) {
        prefs = ctx.applicationContext.getSharedPreferences("backup", Context.MODE_PRIVATE)
        code = prefs.getString("code", "") ?: ""
        lastAt = prefs.getLong("at", 0)
        lastPlace = prefs.getString("place", "") ?: ""
    }

    /** Returns false if [typed] is no complete code. */
    fun useCode(typed: String): Boolean {
        val c = BackupFile.parseCode(typed) ?: return false
        prefs.edit().putString("code", c).apply()
        code = c
        return true
    }

    /** The file as text, for the storage and for the phone page. Null while there is no code. */
    fun text(at: Long = System.currentTimeMillis()): String? {
        if (code.isEmpty()) return null
        val o = Settings.toJson()
        exclude.forEach { o.remove(it) }
        return BackupFile.seal(APP, BuildConfig.VERSION_NAME, at, JSONObject().put("settings", o), code)
    }

    /** Writes the backup of today. True = saved, [lastPlace] says where. */
    suspend fun save(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        try {
            val at = System.currentTimeMillis()
            val place = BackupStore.save(ctx, APP, at, text(at) ?: return@withContext false)
            prefs.edit().putLong("at", at).putString("place", place).apply()
            withContext(Dispatchers.Main) { lastAt = at; lastPlace = place }
            AppLog.i("backup", "saved $place")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.w("backup", "not saved: $e")
            false
        }
    }

    /** The daily copy: only with a code and the storage permission, never asks for anything. */
    suspend fun daily(ctx: Context) {
        if (code.isEmpty() || !Settings.bool("autoBackup") || BackupStore.needsPermission(ctx)) return
        if (BackupStore.fileName(APP, lastAt) != BackupStore.fileName(APP, System.currentTimeMillis())) save(ctx)
    }

    /** Opens [text] with [typed] and applies it. The code becomes the code of this device if it has none yet. */
    suspend fun restore(text: String, typed: String): Restored {
        val data = try {
            withContext(Dispatchers.IO) {
                if (BackupFile.peek(text).app != APP) null else BackupFile.open(text, typed)
            } ?: return Restored.OTHER_APP
        } catch (e: BackupFile.BadCode) {
            return Restored.BAD_CODE
        } catch (e: BackupFile.BadFile) {
            AppLog.w("backup", "not restored: ${e.message}")
            return Restored.BAD_FILE
        }
        val o = data.optJSONObject("settings") ?: return Restored.BAD_FILE
        return withContext(Dispatchers.Main) {
            exclude.forEach { o.remove(it) }
            // a preset sets the colors, so it has to come before the colors the user changed afterwards
            o.remove("preset")?.let { Settings.set("preset", it.toString()) }
            val n = Settings.applyJson(o)
            if (code.isEmpty()) useCode(typed)
            AppLog.i("backup", "restored $n settings")
            Restored.OK
        }
    }
}
