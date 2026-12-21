// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mohdev.alathan.BuildConfig
import com.mohdev.alathan.core.AppLog
import com.mohdev.alathan.core.FBool
import com.mohdev.alathan.core.FChoice
import com.mohdev.alathan.core.FColor
import com.mohdev.alathan.core.FInt
import com.mohdev.alathan.core.FEvents
import com.mohdev.alathan.data.PersonalOccasions
import com.mohdev.alathan.data.WeatherRepository
import com.mohdev.alathan.data.PhotoCredit
import com.mohdev.alathan.core.FText
import com.mohdev.alathan.core.Field
import com.mohdev.alathan.core.LanServer
import com.mohdev.alathan.core.Schema
import com.mohdev.alathan.core.Settings
import com.mohdev.alathan.core.Tri
import com.mohdev.alathan.core.Updater
import kotlinx.coroutines.launch

private sealed class Item {
    class Header(val text: String) : Item()
    class FieldItem(val f: Field, val first: Boolean) : Item()
    class Info(val text: String) : Item()
    class Action(val label: Tri, val run: () -> Unit) : Item()
}

private val PanelBg = Color(0xEE0E1317)
private val Fg = Color(0xFFF1F5F2)
private val Mut = Color(0xFF9FB0A8)
private val Acc = Color(0xFFE8C766)

/** Right-hand settings panel; changes apply live to the screen on the left. D-pad: up/down = move, left/right = change, OK = toggle. */
@Composable
fun SettingsPanel(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val lang = Settings.lang()
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    var status by remember { mutableStateOf("") }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmExampleMosque by remember { mutableStateOf(false) }
    fun useExampleMosque() {
        Settings.set("mosqueUrl", Schema.EXAMPLE_MOSQUE_URL)
        scope.launch { AppState.refreshTimes(ctx) }
    }
    var searchWeatherCity by remember { mutableStateOf(false) }
    var showFontLicenses by remember { mutableStateOf(false) }
    var photoDetails by remember { mutableStateOf<PhotoCredit?>(null) }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    val rows = buildList<Item> {
        var g: Tri? = null
        var firstDone = false
        for (f in Schema.fields) {
            if (f.group != g) { g = f.group; add(Item.Header(f.group.get(lang))) }
            val isFirst = !firstDone && f !is FText && f !is FEvents
            add(Item.FieldItem(f, isFirst)); if (isFirst) firstDone = true
            if (f.key == "mosqueUrl") {
                add(Item.Action(Tri("استخدام مثال: مسجد بيتي – Saarbrücken", "Use example: Byty Mosque – Saarbrücken", "Beispiel verwenden: Byty-Moschee – Saarbrücken")) {
                    val current = Settings.str("mosqueUrl").trim()
                    if (current.isNotEmpty() && current != Schema.EXAMPLE_MOSQUE_URL) confirmExampleMosque = true
                    else useExampleMosque()
                })
                add(Item.Info(prayerStatusText(lang, Settings.str("mosqueUrl").trim())))
                add(Item.Action(Names.reload) { scope.launch { AppState.refreshTimes(ctx) } })
            }
            if (f.key == "weatherLocation") {
                add(Item.Action(Tri("بحث واختيار المدينة", "Find and choose city", "Ort suchen und auswählen")) { searchWeatherCity = true })
            }
            if (f.key == "numberFont") add(Item.Action(Tri("تراخيص الخطوط", "Font licenses", "Schriftlizenzen")) { showFontLicenses = true })
            if (f.key == "photoDim") {
                add(Item.Info(photoStatusText(PhotoPanelState.status, lang)))
                add(Item.Action(Tri("صورة جديدة الآن", "New photo now", "Neues Bild jetzt")) {
                    if (Settings.bool("photoEnabled")) {
                        PhotoPanelState.requestRefresh()
                        status = Tri("طُلب تحديث الصورة", "Photo refresh requested", "Bildaktualisierung angefordert").get(lang)
                    } else status = Tri("فعّل خلفية الصور أولاً", "Enable the photo background first", "Bildhintergrund zuerst aktivieren").get(lang)
                })
                PhotoPanelState.credit?.let { credit ->
                    add(Item.Action(Tri("معلومات الصورة والترخيص", "Photo information and license", "Bildinformationen und Lizenz")) { photoDetails = credit })
                }
            }
            if (f.key == "lanServer" && LanServer.url.isNotEmpty()) add(Item.Info("${Names.lanOpen.get(lang)}\n${LanServer.url}"))
        }
        add(Item.Header(Names.settings.get(lang)))
        if (!BuildConfig.DEBUG) {
            add(Item.Action(Names.checkUpdate) {
                scope.launch {
                    val u = Updater.check(ctx, ignoreSnooze = true)
                    if (u != null) AppState.update = u else status = Names.upToDate.get(lang)
                }
            })
        } else {
            add(Item.Info(Tri("نسخة اختبار مستقلة: التحديثات المنشورة والإحصاءات وتقارير الأعطال عن بعد معطلة.", "Isolated test build: production updates, analytics and remote crash reports are disabled.", "Separate Testversion: Produktionsupdates, Analysen und externe Fehlerberichte sind deaktiviert.").get(lang)))
        }
        add(Item.Action(Names.viewLog) { AppState.showLog = true })
        add(Item.Action(Names.clearLog) { AppLog.clear(); status = Names.done.get(lang) })
        add(Item.Action(Names.reset) { confirmReset = true })
        add(Item.Action(Names.close) { AppState.settingsOpen = false })
        add(Item.Info(Names.privacy.get(lang)))
    }

    Column(modifier.fillMaxHeight().background(PanelBg).padding(16.dp)) {
        Text(Names.settings.get(lang), color = Fg, fontSize = 22.sp)
        if (status.isNotEmpty()) Text(status, color = Acc, fontSize = 14.sp)
        Spacer(Modifier.size(8.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(rows) { item ->
                when (item) {
                    is Item.Header -> Text(item.text, color = Acc, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp))
                    is Item.Info -> Text(item.text, color = Mut, fontSize = 13.sp)
                    is Item.Action -> ActionRow(item.label.get(lang), item.run)
                    is Item.FieldItem -> FieldRow(item.f, lang, if (item.first) Modifier.focusRequester(first) else Modifier)
                }
            }
        }
    }
    photoDetails?.let { credit -> PhotoCreditDialog(credit, lang) { photoDetails = null } }
    if (searchWeatherCity) {
        WeatherSearchDialog(lang, Settings.str("weatherLocation"), onSelect = { city ->
            Settings.set("weatherLocation", WeatherRepository.selectedInput(city))
            searchWeatherCity = false
        }, onDismiss = { searchWeatherCity = false })
    }
    if (showFontLicenses) {
        val licenseText = remember {
            listOf("tajawal", "amiri").joinToString("\n\n") { name ->
                ctx.assets.open("font_licenses/$name.txt").bufferedReader().use { it.readText() }
            }
        }
        AlertDialog(
            onDismissRequest = { showFontLicenses = false },
            title = { Text(Tri("تراخيص الخطوط", "Font licenses", "Schriftlizenzen").get(lang)) },
            text = { Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) { Text(licenseText) } },
            confirmButton = { TextButton(onClick = { showFontLicenses = false }) { Text(Names.close.get(lang)) } },
        )
    }
    if (confirmExampleMosque) {
        AlertDialog(
            onDismissRequest = { confirmExampleMosque = false },
            title = { Text(Tri("تغيير المسجد؟", "Change mosque?", "Moschee wechseln?").get(lang)) },
            text = { Text(Tri("سيُستبدل رابط مسجدك الحالي برابط مسجد بيتي في Saarbrücken. اختره فقط إذا أردت مواقيت هذا المسجد.", "Your current mosque link will be replaced by Byty Mosque in Saarbrücken. Choose it only if you want this mosque’s prayer times.", "Der aktuelle Moschee-Link wird durch die Byty-Moschee in Saarbrücken ersetzt. Wähle sie nur, wenn du deren Gebetszeiten möchtest.").get(lang)) },
            confirmButton = { TextButton(onClick = { confirmExampleMosque = false; useExampleMosque() }) { Text(Tri("استخدام المثال", "Use example", "Beispiel verwenden").get(lang)) } },
            dismissButton = { TextButton(onClick = { confirmExampleMosque = false }) { Text(Tri("إلغاء", "Cancel", "Abbrechen").get(lang)) } },
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(Names.reset.get(lang)) },
            text = { Text(Tri("ستُحذف الإعدادات والمناسبات الخاصة. هل تريد المتابعة؟", "Settings and personal occasions will be reset. Continue?", "Einstellungen und eigene Anlässe werden zurückgesetzt. Fortfahren?").get(lang)) },
            confirmButton = {
                TextButton(onClick = {
                    Settings.resetAll()
                    confirmReset = false
                    status = Names.done.get(lang)
                }) { Text(Names.reset.get(lang)) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(Tri("إلغاء", "Cancel", "Abbrechen").get(lang)) } },
        )
    }
}

@Composable
private fun RowShell(modifier: Modifier, onKey: (Key) -> Boolean, content: @Composable RowScope.() -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.hasFocus }
            .onPreviewKeyEvent { e ->
                // Consume both activation events to avoid a second click on key-up.
                if (isActivate(e.key)) {
                    if (e.type == KeyEventType.KeyDown) onKey(e.key)
                    true
                } else if (e.type == KeyEventType.KeyDown) onKey(e.key) else false
            }
            .clickable { onKey(Key.Enter) }
            .background(if (focused) Color(0x33FFFFFF) else Color(0x14FFFFFF), RoundedCornerShape(10.dp))
            .border(if (focused) 2.dp else 0.dp, if (focused) Acc else Color.Transparent, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) { content() }
}

private fun isActivate(k: Key) = k == Key.DirectionCenter || k == Key.Enter || k == Key.NumPadEnter

@Composable
private fun ActionRow(label: String, run: () -> Unit) {
    RowShell(Modifier, { k -> if (isActivate(k)) { run(); true } else false }) {
        Text(label, color = Acc, fontSize = 16.sp)
    }
}

@Composable
private fun FieldRow(f: Field, lang: String, modifier: Modifier) {
    val label = f.label.get(lang)
    if (f is FEvents) {
        var open by remember { mutableStateOf(false) }
        val count = PersonalOccasions.decode(Settings.str(f.key)).orEmpty().size
        RowShell(modifier, { k -> if (isActivate(k)) { open = true; true } else false }) {
            Text(label, color = Fg, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text("$count / ${PersonalOccasions.MAX_EVENTS} ›", color = Acc, fontSize = 15.sp)
        }
        if (open) PersonalOccasionsDialog(lang) { open = false }
        return
    }
    if (f is FText) {
        var focused by remember { mutableStateOf(false) }
        Column(modifier.fillMaxWidth().onFocusChanged { focused = it.hasFocus }) {
            Text(label, color = if (focused) Acc else Mut, fontSize = 13.sp)
            OutlinedTextField(
                value = Settings.str(f.key),
                onValueChange = { Settings.set(f.key, it.take(f.maxLength)) },
                placeholder = if (f.key == "mosqueUrl") ({ Text(Schema.EXAMPLE_MOSQUE_URL, maxLines = 1) }) else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        return
    }
    val value = Settings.str(f.key)
    fun adjust(dir: Int): Boolean {
        when (f) {
            is FInt -> Settings.set(f.key, (value.toInt() + dir * f.step).coerceIn(f.min, f.max).toString())
            is FBool -> Settings.set(f.key, (value != "true").toString())
            is FChoice -> {
                val i = f.options.indexOfFirst { it.first == value }.coerceAtLeast(0)
                Settings.set(f.key, f.options[(i + dir + f.options.size) % f.options.size].first)
            }
            is FColor -> {
                val p = Schema.palette
                val i = p.indexOf(value.uppercase())
                val n = if (i < 0) 0 else (i + dir + p.size) % p.size
                Settings.set(f.key, p[n])
            }
            is FText, is FEvents -> return false
        }
        return true
    }
    RowShell(modifier, { k ->
        when {
            k == Key.DirectionRight -> adjust(1)
            k == Key.DirectionLeft -> adjust(-1)
            isActivate(k) && (f is FBool) -> adjust(1)
            isActivate(k) -> adjust(1)
            else -> false
        }
    }) {
        Text(label, color = Fg, fontSize = 15.sp, modifier = Modifier.weight(1f))
        when (f) {
            is FColor -> {
                Box(Modifier.size(22.dp).background(Settings.color(f.key), RoundedCornerShape(6.dp)).border(1.dp, Mut, RoundedCornerShape(6.dp)))
                Spacer(Modifier.size(8.dp))
                Text(value, color = Mut, fontSize = 13.sp)
            }
            is FBool -> Text(if (value == "true") "● ON" else "○ OFF", color = if (value == "true") Acc else Mut, fontSize = 15.sp)
            is FChoice -> Text("‹ ${f.options.first { it.first == value }.second.get(lang)} ›", color = Acc, fontSize = 15.sp)
            is FInt -> Text("‹ $value${f.unit} ›", color = Acc, fontSize = 15.sp)
            is FText, is FEvents -> {}
        }
    }
}
