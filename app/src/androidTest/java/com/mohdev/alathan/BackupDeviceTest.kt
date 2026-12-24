package com.mohdev.alathan

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mohdev.alathan.core.Backup
import com.mohdev.alathan.core.BackupStore
import com.mohdev.alathan.core.LanServer
import com.mohdev.alathan.core.Settings
import com.mohdev.alathan.ui.AppState
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.Socket
import java.net.URI

/** Run by scripts/test-backup.sh: [before] in one installation, [after] in the next one, with an uninstall in between. */
@RunWith(AndroidJUnit4::class)
class BackupDeviceTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context = ins.targetContext
    private val code = "ABCD-EFGH-JKLM-NPQR"
    private val day = 86_400_000L

    private fun main(run: () -> Unit) = ins.runOnMainSync(run)
    private fun shell(cmd: String) =
        ParcelFileDescriptor.AutoCloseInputStream(ins.uiAutomation.executeShellCommand(cmd)).use { String(it.readBytes()) }

    /** One request to the phone control page, as the browser sends it. */
    private fun page(method: String, path: String, body: String = ""): String {
        val u = URI(LanServer.url)
        Socket("127.0.0.1", u.port).use { s ->
            val b = body.toByteArray()
            s.getOutputStream().apply {
                write("$method $path?${u.query} HTTP/1.1\r\nContent-Length: ${b.size}\r\n\r\n".toByteArray()); write(b); flush()
            }
            return String(s.getInputStream().readBytes())
        }
    }

    @Test
    fun before() = runBlocking {
        assertFalse("no storage permission", BackupStore.needsPermission(ctx))
        assertFalse("saved without a code", Backup.save(ctx))
        main { Backup.useCode(code); Settings.set("accentColor", "#123456"); Settings.set("language", "de") }
        val now = System.currentTimeMillis()
        for (i in 9 downTo 1) BackupStore.save(ctx, Backup.APP, now - i * day, Backup.text(now - i * day)!!)
        assertTrue(Backup.save(ctx))
        assertTrue("second backup of the day", Backup.save(ctx))
        val names = BackupStore.list(ctx, Backup.APP).map { it.name }
        assertEquals(names.toString(), 7, names.size)
        assertEquals(BackupStore.fileName(Backup.APP, now), names.first())
        assertEquals("one file per day", names.size, names.toSet().size)
    }

    @Test
    fun after() = runBlocking {
        assertEquals("a new installation has no code", "", Backup.code)
        assertEquals("system", Settings.str("language"))
        val found = BackupStore.list(ctx, Backup.APP)
        val name = BackupStore.fileName(Backup.APP, System.currentTimeMillis())
        val text = if (Build.VERSION.SDK_INT < 29) {
            assertEquals("files of the earlier installation", 7, found.size)
            BackupStore.read(ctx, found.first())
        } else {
            assertEquals("Android hides the files of the earlier installation", 0, found.size)
            shell("cat /sdcard/Download/MohApps/$name")
        }
        assertFalse("readable settings", text.contains("accentColor"))
        assertEquals(Backup.Restored.BAD_CODE, Backup.restore(text, "ABCD-EFGH-JKLM-NPQS"))
        assertEquals("system", Settings.str("language"))
        assertEquals(Backup.Restored.BAD_FILE, Backup.restore("{}", code))
        assertEquals(Backup.Restored.OK, Backup.restore(text, code))
        assertEquals("#123456", Settings.str("accentColor"))
        assertEquals("de", Settings.str("language"))
        assertEquals(code, Backup.code)

        // the same way over the phone control page
        main { LanServer.start(ctx) }
        Thread.sleep(500)
        val file = page("GET", "/backup").substringAfter("\r\n\r\n")
        main { Settings.set("accentColor", "#654321") }
        val answer = page("POST", "/api/restore", JSONObject().put("file", file).put("code", code).toString())
        assertTrue(answer, answer.contains("\"OK\""))
        assertEquals("#123456", Settings.str("accentColor"))
        main { LanServer.stop() }
    }

    /** Pictures for a look at the window; no check. */
    @Test
    fun pictures() {
        main { Settings.set("language", "ar"); Settings.set("stats", "false") }   // the emulator is no device for the dashboard
        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Thread.sleep(12_000)
        main { AppState.settingsOpen = true; AppState.backupOpen = true }
        Thread.sleep(4_000)
        shell("screencap -p /sdcard/backup-1.png")
        main { Backup.useCode(code) }
        runBlocking { Backup.save(ctx) }
        Thread.sleep(3_000)
        shell("screencap -p /sdcard/backup-2.png")
        main { AppState.backupOpen = false }
    }
}
