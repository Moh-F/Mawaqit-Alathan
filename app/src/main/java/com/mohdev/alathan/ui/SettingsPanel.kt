// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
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

private val PanelBg = Color(0xFF101D27)
private val Fg = Color(0xFFF1F5F2)
private val Mut = Color(0xFFA8BBC7)
private val Acc = Color(0xFFEACD90)

/** Two-level settings menu. OK opens an editor, never changes a numeric value implicitly. */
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
    var group by remember { mutableStateOf<Tri?>(null) }
    val systemGroup = Schema.fields.last().group
    val groups = Schema.fields.map { it.group }.distinct()
    val categoryState = androidx.compose.foundation.lazy.rememberLazyListState()
    var lastCategory by remember { mutableStateOf<Tri?>(null) }
    val returnIndex = groups.indexOfFirst { it == lastCategory }.coerceAtLeast(0)
    BackHandler(group != null) { group = null }
    LaunchedEffect(group) {
        if (group == null) {
            androidx.compose.runtime.withFrameNanos { }
            val layout = categoryState.layoutInfo
            val row = layout.visibleItemsInfo.firstOrNull { it.index == returnIndex }
            if (row == null || row.offset < layout.viewportStartOffset ||
                row.offset + row.size > layout.viewportEndOffset) {
                categoryState.scrollToItem(returnIndex)
            }
        }
        androidx.compose.runtime.withFrameNanos { }
        runCatching { first.requestFocus() }
    }

    val rows = buildList<Item> {
        if (group == null) {
            groups.forEach { category -> add(Item.Action(category) { lastCategory = category; group = category }) }
            add(Item.Action(Names.close) { AppState.settingsOpen = false })
        }
        var firstDone = false
        for (f in Schema.fields.filter { it.group == group }) {
            val isFirst = !firstDone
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
                if (PhotoPanelState.failureCode.isNotBlank()) add(Item.Info(Tri("تشخيص المصدر", "Source diagnostics", "Quellendiagnose").get(lang) + ": " + PhotoPanelState.failureCode))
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
        if (group == systemGroup) {
        add(Item.Header(Tri("معلومات وصيانة", "Information & maintenance", "Information & Wartung").get(lang)))
        add(Item.Info("${Names.appName.get(lang)} · v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"))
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
        add(Item.Info(Names.privacy.get(lang)))
        }
    }

    Column(modifier.fillMaxHeight().background(PanelBg).padding(16.dp)) {
        Text(Names.appName.get(lang), color = Acc, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(group?.get(lang) ?: Names.settings.get(lang), color = Fg, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        if (group != null) ActionRow(Tri("العودة إلى الأقسام", "All settings categories", "Alle Einstellungsbereiche").get(lang), { group = null })
        if (status.isNotEmpty()) Text(status, color = Acc, fontSize = 14.sp)
        Spacer(Modifier.size(8.dp))
        androidx.compose.runtime.key(group) {
        LazyColumn(Modifier.weight(1f), state = if (group == null) categoryState else androidx.compose.foundation.lazy.rememberLazyListState(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(rows.size) { index ->
                val item = rows[index]
                when (item) {
                    is Item.Header -> Text(item.text, color = Acc, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp))
                    is Item.Info -> Text(item.text, color = Mut, fontSize = 13.sp)
                    is Item.Action -> ActionRow(item.label.get(lang), item.run, if (group == null && index == returnIndex) Modifier.focusRequester(first) else Modifier)
                    is Item.FieldItem -> FieldRow(item.f, lang, if (item.first) Modifier.focusRequester(first) else Modifier)
                }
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
                    if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) onKey(e.key)
                    true
                } else false
            }
            .clickable { onKey(Key.Enter) }
            .background(if (focused) Color(0xFF324B55) else Color(0xFF1B303C), RoundedCornerShape(14.dp))
            .border(if (focused) 2.dp else 0.dp, if (focused) Acc else Color.Transparent, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) { content() }
}

private fun isActivate(k: Key) = k == Key.DirectionCenter || k == Key.Enter || k == Key.NumPadEnter

@Composable
private fun ActionRow(label: String, run: () -> Unit, modifier: Modifier = Modifier) {
    RowShell(modifier, { k -> if (isActivate(k)) { run(); true } else false }) {
        Text(label, color = Fg, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text("›", color = Acc, fontSize = 20.sp)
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
    val value = Settings.str(f.key)
    var edit by remember(f.key) { mutableStateOf(false) }
    RowShell(modifier, { k ->
        when {
            isActivate(k) -> {
                if (f is FBool) Settings.set(f.key, (!Settings.bool(f.key)).toString()) else edit = true
                true
            }
            else -> false
        }
    }) {
        Text(label, color = Fg, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.size(12.dp))
        when (f) {
            is FColor -> {
                Box(Modifier.size(22.dp).background(Settings.color(f.key), RoundedCornerShape(6.dp)).border(1.dp, Mut, RoundedCornerShape(6.dp)))
                Text("  ›", color = Acc)
            }
            is FBool -> Text(if (value == "true") "● ON" else "○ OFF", color = if (value == "true") Acc else Mut, fontSize = 15.sp)
            is FChoice -> Text(f.options.firstOrNull { it.first == value }?.second?.get(lang).orEmpty() + "  ›", color = Acc, fontSize = 14.sp, modifier = Modifier.widthIn(max = 160.dp), maxLines = 2)
            is FInt -> Text("$value ${f.unit}  ›", color = Acc, fontSize = 15.sp)
            is FText -> Text(if (value.isBlank()) "—  ›" else value, color = Acc, fontSize = 13.sp, modifier = Modifier.widthIn(max = 140.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            is FEvents -> Unit
        }
    }
    if (edit) FieldEditor(f, lang) { edit = false }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun FieldEditor(f: Field, lang: String, dismiss: () -> Unit) {
    var draft by remember(f.key) { mutableStateOf(Settings.str(f.key)) }
    val apply = { Settings.set(f.key, draft.trim()); dismiss() }
    val applyLabel = Tri("حفظ", "Save", "Speichern").get(lang)
    val cancelLabel = Tri("إلغاء", "Cancel", "Abbrechen").get(lang)
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(f.label.get(lang)) },
        text = {
            when (f) {
                is FText -> {
                    val keyboard = LocalSoftwareKeyboardController.current
                    val focus = LocalFocusManager.current
                    OutlinedTextField(
                        value = draft, onValueChange = { draft = it.take(f.maxLength) },
                        singleLine = f.key != "photoLinks",
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); focus.clearFocus(force = true); apply() }),
                        placeholder = if (f.key == "mosqueUrl") ({ Text(Schema.EXAMPLE_MOSQUE_URL, maxLines = 1) }) else null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is FInt -> {
                    val current = draft.toIntOrNull() ?: f.def
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$current ${f.unit}", color = MaterialTheme.colorScheme.primary, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = { draft = (current - f.step).coerceIn(f.min, f.max).toString() },
                                enabled = current > f.min, modifier = Modifier.weight(1f)) { Text("−", fontSize = 26.sp) }
                            Button(onClick = { draft = (current + f.step).coerceIn(f.min, f.max).toString() },
                                enabled = current < f.max, modifier = Modifier.weight(1f)) { Text("+", fontSize = 26.sp) }
                        }
                    }
                }
                is FChoice -> Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    f.options.forEach { (key, title) ->
                        TextButton(onClick = { draft = key }, modifier = Modifier.fillMaxWidth()) {
                            Text((if (draft == key) "●  " else "○  ") + title.get(lang))
                        }
                    }
                }
                is FColor -> Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    (listOf(draft) + Schema.palette).distinct().forEach { color ->
                        TextButton(onClick = { draft = color }, modifier = Modifier.fillMaxWidth()) {
                            val argb = 0xFF000000L or (color.removePrefix("#").toLongOrNull(16) ?: 0L)
                            Box(Modifier.size(24.dp).background(Color(argb.toInt()), RoundedCornerShape(5.dp)).border(1.dp, Mut, RoundedCornerShape(5.dp)))
                            Spacer(Modifier.size(12.dp))
                            Text((if (draft == color) "●  " else "○  ") + color)
                        }
                    }
                }
                else -> Unit
            }
        },
        confirmButton = {
            val keyboard = LocalSoftwareKeyboardController.current
            val focus = LocalFocusManager.current
            TextButton(onClick = { keyboard?.hide(); focus.clearFocus(force = true); apply() }) { Text(applyLabel) }
        },
        dismissButton = {
            val keyboard = LocalSoftwareKeyboardController.current
            val focus = LocalFocusManager.current
            TextButton(onClick = { keyboard?.hide(); focus.clearFocus(force = true); dismiss() }) { Text(cancelLabel) }
        },
    )
}
