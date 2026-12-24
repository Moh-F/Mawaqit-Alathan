// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohdev.alathan.core.Backup
import com.mohdev.alathan.core.BackupFile
import com.mohdev.alathan.core.BackupStore
import com.mohdev.alathan.core.Settings
import com.mohdev.alathan.core.Tri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Texts of the backup window. Shared file: change it in App-Template, then run scripts/sync-backup.py. */
object BackupNames {
    val title = Tri("النسخ الاحتياطي", "Backup", "Sicherung")
    val intro = Tri(
        "تُحفظ إعداداتك في ملف مشفّر يبقى على الجهاز حتى لو حذفت التطبيق. لا يفتحه إلا رمز النسخ الاحتياطي.",
        "Your settings are saved in an encrypted file that stays on the device even if you uninstall the app. Only the backup code opens it.",
        "Ihre Einstellungen werden in einer verschlüsselten Datei gespeichert, die auch nach dem Deinstallieren bleibt. Nur der Sicherungscode öffnet sie.")
    val newCode = Tri("إنشاء رمز جديد", "Create a new code", "Neuen Code erstellen")
    val haveCode = Tri("عندي رمز من تطبيق أو جهاز آخر", "I have a code from another app or device", "Ich habe einen Code aus einer anderen App oder von einem anderen Gerät")
    val yourCode = Tri("رمز النسخ الاحتياطي", "Backup code", "Sicherungscode")
    val keep = Tri(
        "احفظه خارج هذا الجهاز. إذا ضاع فلا يستطيع أحد فتح النسخة. يمكنك استخدام الرمز نفسه في كل التطبيقات.",
        "Keep it somewhere else than on this device. If it is lost, nobody can open the backup. You can use the same code in all apps.",
        "Bewahren Sie ihn außerhalb dieses Geräts auf. Geht er verloren, kann niemand die Sicherung öffnen. Sie können denselben Code in allen Apps verwenden.")
    val copy = Tri("نسخ الرمز", "Copy the code", "Code kopieren")
    val save = Tri("احفظ نسخة الآن", "Back up now", "Jetzt sichern")
    val last = Tri("آخر نسخة:", "Last backup:", "Letzte Sicherung:")
    val restore = Tri("استعادة نسخة", "Restore a backup", "Sicherung wiederherstellen")
    val pick = Tri("اختيار ملف", "Choose a file", "Datei auswählen")
    val fromPhone = Tri(
        "نسخة من تثبيت سابق أو جهاز آخر: فعّل «التحكم من الهاتف» وارفع الملف من صفحة التحكم.",
        "A backup from an earlier installation or another device: switch on phone control and upload the file on the control page.",
        "Sicherung einer früheren Installation oder eines anderen Geräts: Handy-Steuerung einschalten und die Datei auf der Steuerungsseite hochladen.")
    val confirm = Tri("استبدال الإعدادات الحالية بإعدادات هذه النسخة؟", "Replace the current settings with the ones from this backup?", "Aktuelle Einstellungen durch diese Sicherung ersetzen?")
    val doRestore = Tri("استعادة", "Restore", "Wiederherstellen")
    val back = Tri("رجوع", "Back", "Zurück")
    val ok = Tri("متابعة", "Continue", "Weiter")
    val saved = Tri("حُفظت النسخة", "Backup saved", "Sicherung gespeichert")
    val notSaved = Tri("تعذّر حفظ النسخة", "The backup could not be saved", "Die Sicherung konnte nicht gespeichert werden")
    val noPermission = Tri("يحتاج التطبيق إذن التخزين ليحفظ الملف خارج مجلده", "The app needs the storage permission to keep the file outside its own folder", "Die App benötigt die Speicherberechtigung, um die Datei außerhalb ihres Ordners abzulegen")
    val restored = Tri("عادت إعداداتك", "Your settings are back", "Ihre Einstellungen sind wieder da")
    val badCode = Tri("الرمز لا يفتح هذه النسخة", "This code does not open the backup", "Dieser Code öffnet die Sicherung nicht")
    val shortCode = Tri("الرمز 16 حرفاً ورقماً", "The code has 16 letters and digits", "Der Code hat 16 Buchstaben und Ziffern")
    val badFile = Tri("الملف ليس نسخة احتياطية سليمة", "This file is not a valid backup", "Diese Datei ist keine gültige Sicherung")
    val otherApp = Tri("هذه نسخة تطبيق آخر", "This backup belongs to another app", "Diese Sicherung gehört zu einer anderen App")

    fun of(r: Backup.Restored): Tri = when (r) {
        Backup.Restored.OK -> restored
        Backup.Restored.BAD_CODE -> badCode
        Backup.Restored.BAD_FILE -> badFile
        Backup.Restored.OTHER_APP -> otherApp
    }
}

private enum class Page { MAIN, ENTER_CODE, CONFIRM }

/** Create the code, save, restore. Everything can be reached with the remote. */
@Composable
fun BackupDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val lang = Settings.lang()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val tv = remember { isTv(ctx) }
    var page by remember { mutableStateOf(Page.MAIN) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var file by remember { mutableStateOf<String?>(null) }   // the backup to restore, still encrypted
    var files by remember { mutableStateOf(emptyList<BackupStore.Entry>()) }
    var allowed by remember { mutableStateOf(!BackupStore.needsPermission(ctx)) }
    LaunchedEffect(allowed, Backup.lastAt) {
        files = withContext(Dispatchers.IO) { runCatching { BackupStore.list(ctx, Backup.APP) }.getOrDefault(emptyList()) }
    }

    fun save() = scope.launch {
        busy = true
        status = (if (Backup.save(ctx)) BackupNames.saved else BackupNames.notSaved).get(lang)
        busy = false
    }

    fun load(read: () -> String) = scope.launch {
        val t = withContext(Dispatchers.IO) { runCatching(read).getOrNull() }
        if (t == null || !BackupFile.looksLikeBackup(t)) status = BackupNames.badFile.get(lang)
        else { file = t; status = ""; page = Page.CONFIRM }
    }

    fun restore(code: String) = scope.launch {
        val text = file ?: return@launch
        busy = true
        val r = Backup.restore(text, code)
        busy = false
        // a backup with a different code than the one of this device: ask for it
        val ask = r == Backup.Restored.BAD_CODE
        status = if (ask && page == Page.CONFIRM) "" else BackupNames.of(r).get(lang)
        page = if (ask) Page.ENTER_CODE else Page.MAIN
        if (!ask) file = null
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        allowed = ok
        if (!ok) status = BackupNames.noPermission.get(lang)
        else if (Backup.code.isNotEmpty()) save()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        Backup.picking = false
        if (uri != null) load { BackupStore.read(ctx, uri) }
    }

    val first = remember { FocusRequester() }
    LaunchedEffect(page, Backup.code.isEmpty()) { delay(150); runCatching { first.requestFocus() } }

    @Composable
    fun Choice(label: Tri, modifier: Modifier = Modifier, run: () -> Unit) {
        Button(onClick = { if (!busy) run() }, modifier = modifier.fillMaxWidth().focusRing()) { Text(label.get(lang)) }
    }

    AlertDialog(
        onDismissRequest = { if (page == Page.MAIN) onClose() else { page = Page.MAIN; status = "" } },
        title = { Text((if (page == Page.CONFIRM) BackupNames.restore else BackupNames.title).get(lang)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.primary)
                when (page) {
                    Page.MAIN -> {
                        if (Backup.code.isEmpty()) {
                            Text(BackupNames.intro.get(lang))
                            Choice(BackupNames.newCode, Modifier.focusRequester(first)) { Backup.useCode(BackupFile.newCode()); status = "" }
                            Choice(BackupNames.haveCode) { typed = ""; status = ""; page = Page.ENTER_CODE }
                        } else {
                            Text(BackupNames.yourCode.get(lang), fontSize = 13.sp)
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(Backup.code, fontFamily = FontFamily.Monospace, fontSize = 22.sp)
                            }
                            Text(BackupNames.keep.get(lang), fontSize = 13.sp)
                            Choice(BackupNames.save, Modifier.focusRequester(first)) {
                                if (BackupStore.needsPermission(ctx)) permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) else save()
                            }
                            if (!tv) Choice(BackupNames.copy) { clipboard.setText(AnnotatedString(Backup.code)); status = Names.done.get(lang) }
                            if (Backup.lastPlace.isNotEmpty()) Text("${BackupNames.last.get(lang)} \u2068${Backup.lastPlace}\u2069", fontSize = 13.sp)
                        }
                        Text(BackupNames.restore.get(lang), fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                        for (f in files.take(5)) Choice(f.name.removePrefix("${Backup.APP}-backup-").removeSuffix(".json").let { Tri(it, it, it) }) {
                            load { BackupStore.read(ctx, f) }
                        }
                        // before Android 10 the files of an earlier installation are found again, but only with the permission
                        if (!allowed) Choice(BackupNames.pick) { permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) }
                        else if (!tv) Choice(BackupNames.pick) {
                            // some providers know no type for .json files
                            Backup.picking = true
                            runCatching { picker.launch(arrayOf("*/*")) }.onFailure { Backup.picking = false; status = BackupNames.fromPhone.get(lang) }
                        }
                        Text(BackupNames.fromPhone.get(lang), fontSize = 13.sp)
                    }
                    Page.ENTER_CODE -> {
                        Text(BackupNames.yourCode.get(lang))
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = typed,
                                onValueChange = { typed = it.uppercase().take(24) },
                                singleLine = true,
                                placeholder = { Text("XXXX-XXXX-XXXX-XXXX") },
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
                                modifier = Modifier.fillMaxWidth().focusRequester(first),
                            )
                        }
                        Choice(BackupNames.ok) {
                            when {
                                BackupFile.parseCode(typed) == null -> status = BackupNames.shortCode.get(lang)
                                file != null -> restore(typed)
                                else -> { Backup.useCode(typed); status = ""; page = Page.MAIN }
                            }
                        }
                    }
                    Page.CONFIRM -> {
                        file?.let { runCatching { BackupFile.peek(it) }.getOrNull() }?.let { h ->
                            val day = android.text.format.DateFormat.getMediumDateFormat(ctx).format(java.util.Date(h.at))
                            Text("$day · \u2068v${h.version}\u2069")
                        }
                        Text(BackupNames.confirm.get(lang))
                        Choice(BackupNames.doRestore, Modifier.focusRequester(first)) {
                            if (Backup.code.isEmpty()) { typed = ""; page = Page.ENTER_CODE } else restore(Backup.code)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (page == Page.MAIN) onClose() else { page = Page.MAIN; file = null; status = "" } },
                modifier = Modifier.focusRing(),
            ) { Text((if (page == Page.MAIN) Names.close else BackupNames.back).get(lang)) }
        },
    )
}

private fun isTv(ctx: Context): Boolean =
    ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) || ctx.packageManager.hasSystemFeature("amazon.hardware.fire_tv")
