// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mohdev.alathan.core.Tri
import com.mohdev.alathan.data.WeatherFailure
import com.mohdev.alathan.data.WeatherLocation
import com.mohdev.alathan.data.WeatherLocationException
import com.mohdev.alathan.data.WeatherRepository
import kotlinx.coroutines.CancellationException

@Composable
internal fun WeatherSearchDialog(lang: String, initial: String, onSelect: (WeatherLocation) -> Unit, onDismiss: () -> Unit) {
    fun label(ar: String, en: String, de: String) = Tri(ar, en, de).get(lang)
    var query by remember { mutableStateOf(if ('|' in initial) initial.substringBefore(',').trim() else initial) }
    var serial by remember { mutableIntStateOf(0) }
    var request by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<WeatherFailure?>(null) }
    var cities by remember { mutableStateOf<List<WeatherLocation>>(emptyList()) }
    LaunchedEffect(request) {
        val search = request ?: return@LaunchedEffect
        loading = true
        error = null
        cities = emptyList()
        try {
            cities = WeatherRepository.search(search.second, lang)
            if (cities.isEmpty()) error = WeatherFailure.NOT_FOUND
        } catch (e: CancellationException) {
            throw e
        } catch (e: WeatherLocationException) {
            error = e.failure
        } catch (_: Exception) {
            error = WeatherFailure.UNAVAILABLE
        } finally { loading = false }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(label("البحث عن مدينة الطقس", "Find weather city", "Wetterort suchen")) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                OutlinedTextField(query, onValueChange = {
                    query = it.take(180)
                    request = null
                    cities = emptyList()
                    error = null
                    loading = false
                }, singleLine = true,
                    label = { Text(label("المدينة، رمز الدولة (مثال: Saarbrücken, DE)", "City, country code (e.g. Saarbrücken, DE)", "Ort, Ländercode (z. B. Saarbrücken, DE)")) },
                    modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { request = ++serial to query.trim() }, enabled = query.isNotBlank() && !loading) {
                    Text(label("بحث عبر Open-Meteo", "Search via Open-Meteo", "Suche über Open-Meteo"))
                }
                if (loading) Text(label("جاري البحث…", "Searching…", "Suche läuft…"))
                error?.let {
                    Text(when (it) {
                        WeatherFailure.NOT_FOUND -> label("لا نتائج. جرّب الاسم المحلي أو رمز الدولة.", "No results. Try the local name or country code.", "Keine Ergebnisse. Ortsnamen oder Ländercode versuchen.")
                        WeatherFailure.INVALID -> label("تحقق من الاسم أو الإحداثيات.", "Check the name or coordinates.", "Ort oder Koordinaten prüfen.")
                        else -> label("تعذر البحث. أعد المحاولة.", "Search failed. Try again.", "Suche fehlgeschlagen. Erneut versuchen.")
                    })
                }
                if (cities.isNotEmpty()) {
                    Text(label("اختر المدينة الصحيحة:", "Choose the correct location:", "Richtigen Ort auswählen:"))
                    Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                        cities.forEach { city ->
                            TextButton(onClick = { onSelect(city) }, modifier = Modifier.fillMaxWidth()) { Text(city.label) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(Names.close.get(lang)) } },
    )
}
