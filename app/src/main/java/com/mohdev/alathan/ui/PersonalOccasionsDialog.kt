// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mohdev.alathan.core.Settings
import com.mohdev.alathan.core.Tri
import com.mohdev.alathan.data.DatedPrayerRows
import com.mohdev.alathan.data.PersonalOccasion
import com.mohdev.alathan.data.PersonalOccasions
import java.util.UUID

private const val KEY = "personalOccasions"

@Composable
internal fun PersonalOccasionsDialog(lang: String, onClose: () -> Unit) {
    fun tr(ar: String, en: String, de: String) = Tri(ar, en, de).get(lang)
    val raw = Settings.str(KEY)
    val entries = remember(raw) { PersonalOccasions.decode(raw).orEmpty() }
    // null = list, empty id = new entry, otherwise edit existing entry.
    var editing by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf("") }

    fun current() = PersonalOccasions.decode(Settings.str(KEY)).orEmpty()
    val editId = editing
    val existing = entries.firstOrNull { it.id == editId }

    if (editId != null) {
        PersonalOccasionEditor(
            lang = lang,
            event = existing,
            creating = editId.isEmpty(),
            onCancel = { editing = null; error = "" },
            onSave = { event ->
                val latest = current()
                val updated = when {
                    editId.isEmpty() && latest.size < PersonalOccasions.MAX_EVENTS -> latest + event
                    editId.isNotEmpty() && latest.any { it.id == editId } -> latest.map { if (it.id == editId) event else it }
                    else -> null
                }
                if (updated != null && Settings.set(KEY, PersonalOccasions.encode(updated))) {
                    editing = null
                    error = ""
                    true
                } else false
            },
            onDelete = if (existing != null) ({
                val latest = current().filterNot { it.id == existing.id }
                if (Settings.set(KEY, PersonalOccasions.encode(latest))) {
                    editing = null
                    error = ""
                } else error = tr("لم يتم الحذف", "Could not delete", "Löschen fehlgeschlagen")
            }) else null,
        )
        return
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("المناسبات الخاصة", "Personal occasions", "Eigene Anlässe")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("التوقيت المحلي للجهاز · حتى 20 مناسبة", "Device local time · up to 20 occasions", "Lokale Gerätezeit · bis zu 20 Anlässe"))
                if (entries.isEmpty()) Text(tr("لا توجد مناسبات خاصة", "No personal occasions", "Keine eigenen Anlässe"))
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(entries, key = { it.id }) { event ->
                        OutlinedButton(onClick = { editing = event.id }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text(event.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val invalid = PersonalOccasions.target(event.dateTime) == null
                                val state = when {
                                    invalid -> tr("وقت محلي غير صالح", "Invalid local time", "Ungültige lokale Zeit")
                                    !event.enabled -> tr("معطّلة", "Disabled", "Deaktiviert")
                                    else -> tr("مفعّلة", "Enabled", "Aktiv")
                                }
                                Text("${event.dateTime} · $state", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(tr("تعديل", "Edit", "Bearbeiten"), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { editing = "" }, enabled = entries.size < PersonalOccasions.MAX_EVENTS) {
                Text(tr("إضافة", "Add", "Hinzufügen"))
            }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(tr("إغلاق", "Close", "Schließen")) } },
    )
}

@Composable
private fun PersonalOccasionEditor(
    lang: String,
    event: PersonalOccasion?,
    creating: Boolean,
    onCancel: () -> Unit,
    onSave: (PersonalOccasion) -> Boolean,
    onDelete: (() -> Unit)?,
) {
    fun tr(ar: String, en: String, de: String) = Tri(ar, en, de).get(lang)
    val id = remember(event?.id) { event?.id ?: UUID.randomUUID().toString() }
    var title by remember(id) { mutableStateOf(event?.title.orEmpty()) }
    var dateTime by remember(id) { mutableStateOf(event?.dateTime ?: DatedPrayerRows.dateKey(System.currentTimeMillis(), 1) + " 09:00") }
    var enabled by remember(id) { mutableStateOf(event?.enabled ?: true) }
    var error by remember(id) { mutableStateOf("") }
    var confirmDelete by remember(id) { mutableStateOf(false) }
    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(tr("حذف المناسبة؟", "Delete occasion?", "Anlass löschen?")) },
            text = { Text(title) },
            confirmButton = { TextButton(onClick = onDelete) { Text(tr("حذف", "Delete", "Löschen")) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("إلغاء", "Cancel", "Abbrechen")) } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (creating) tr("إضافة مناسبة", "Add occasion", "Anlass hinzufügen") else tr("تعديل المناسبة", "Edit occasion", "Anlass bearbeiten")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(PersonalOccasions.MAX_TITLE); error = "" },
                    label = { Text(tr("اسم المناسبة", "Occasion name", "Name des Anlasses")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dateTime,
                    onValueChange = { dateTime = it.take(24); error = "" },
                    label = { Text(tr("التاريخ والوقت المحلي", "Local date and time", "Lokales Datum und Uhrzeit")) },
                    placeholder = { Text("YYYY-MM-DD HH:MM") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("YYYY-MM-DD HH:MM", style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = enabled, onCheckedChange = { enabled = it })
                    Text(tr("إظهار العدّاد", "Enable occasion", "Anlass aktivieren"))
                }
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                if (onDelete != null) TextButton(onClick = { confirmDelete = true }) {
                    Text(tr("حذف المناسبة", "Delete occasion", "Anlass löschen"), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (!creating && event == null) {
                    error = tr("لم تعد المناسبة موجودة", "This occasion no longer exists", "Dieser Anlass existiert nicht mehr")
                } else {
                    val edited = PersonalOccasions.create(id, title, dateTime, enabled)
                    if (edited == null || PersonalOccasions.target(edited.dateTime) == null) {
                        error = tr("تحقّق من الاسم والتاريخ والوقت المحلي", "Check the name, date and local time", "Name, Datum und lokale Uhrzeit prüfen")
                    } else if (!onSave(edited)) {
                        error = tr("تعذّر الحفظ؛ أعد المحاولة", "Could not save; try again", "Speichern fehlgeschlagen; erneut versuchen")
                    }
                }
            }) { Text(tr("حفظ", "Save", "Speichern")) }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(tr("إلغاء", "Cancel", "Abbrechen")) } },
    )
}
