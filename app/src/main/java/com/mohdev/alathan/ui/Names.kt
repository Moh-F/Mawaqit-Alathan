// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.ui

import com.mohdev.alathan.core.Tri

object Names {
    val appName = Tri("مواقيت الأذان", "Mawaqit Alathan", "Mawaqit Alathan")
    val prayer = mapOf(
        "fajr" to Tri("الفجر", "Fajr", "Fadschr"),
        "sunrise" to Tri("الشروق", "Sunrise", "Sonnenaufgang"),
        "dhuhr" to Tri("الظهر", "Dhuhr", "Dhuhr"),
        "asr" to Tri("العصر", "Asr", "Asr"),
        "maghrib" to Tri("المغرب", "Maghrib", "Maghrib"),
        "isha" to Tri("العشاء", "Isha", "Ischa"),
    )
    val sunrise = Tri("الشروق", "Sunrise", "Sonnenaufgang")
    val jumua = Tri("الجمعة", "Jumua", "Freitag")
    val next = Tri("القادمة", "Next", "Nächstes")
    val tomorrow = Tri("غداً", "tomorrow", "morgen")
    val iqama = Tri("الإقامة", "Iqama", "Iqama")
    val moonNew = Tri("محاق", "New moon", "Neumond")
    val moonWaxingCrescent = Tri("هلال متزايد", "Waxing crescent", "Zunehmende Sichel")
    val moonFirstQuarter = Tri("تربيع أول", "First quarter", "Erstes Viertel")
    val moonWaxingGibbous = Tri("أحدب متزايد", "Waxing gibbous", "Zunehmender Mond")
    val moonFull = Tri("بدر", "Full moon", "Vollmond")
    val moonWaningGibbous = Tri("أحدب متناقص", "Waning gibbous", "Abnehmender Mond")
    val moonLastQuarter = Tri("تربيع أخير", "Last quarter", "Letztes Viertel")
    val moonWaningCrescent = Tri("هلال متناقص", "Waning crescent", "Abnehmende Sichel")
    val hour = Tri("ساعة", "hour", "Stunde")
    val minute = Tri("دقيقة", "minute", "Minute")
    val second = Tri("ثانية", "second", "Sekunde")
    val loading = Tri("جارٍ تحميل المواقيت…", "Loading prayer times…", "Gebetszeiten werden geladen…")
    val noData = Tri("لا توجد بيانات. تحقق من الاتصال بالإنترنت.", "No data. Check the internet connection.", "Keine Daten. Internetverbindung prüfen.")
    val hint = Tri("زر OK أو القائمة = الإعدادات", "Press OK or Menu = settings", "OK oder Menü = Einstellungen")
    // Saved rows are valid for their exact mosque and date; they are not described as old times.
    val stale = Tri("مواقيت محفوظة لليوم", "saved times for today", "gespeicherte Zeiten für heute")
    val timesOnline = Tri("● أونلاين", "● Online", "● Online")
    val timesSaved = Tri("⚠ تعذّر تحديث مواقيت المسجد — تُعرض المواقيت المحفوظة لهذا اليوم", "⚠ Could not refresh the mosque times — showing today's saved times", "⚠ Moscheezeiten konnten nicht aktualisiert werden – gespeicherte Zeiten für heute werden angezeigt")
    val timesOfflineSaved = Tri("⚠ لا يوجد اتصال بالإنترنت — تُعرض مواقيت المسجد المحفوظة لهذا اليوم", "⚠ No internet connection — showing today's saved mosque times", "⚠ Keine Internetverbindung – gespeicherte Moscheezeiten für heute werden angezeigt")
    val timesOfflineNone = Tri("⚠ لا يوجد اتصال بالإنترنت ولا تتوفر مواقيت محفوظة لهذا المسجد ولهذا اليوم", "⚠ No internet connection and no saved times for this mosque and date", "⚠ Keine Internetverbindung und keine gespeicherten Zeiten für diese Moschee und diesen Tag")
    val loadingStep = Tri("تحميل الإعدادات", "Loading settings", "Einstellungen laden")
    val updateStep = Tri("فحص التحديثات", "Checking for updates", "Nach Updates suchen")
    val timesStep = Tri("جلب أوقات الصلاة", "Fetching prayer times", "Gebetszeiten abrufen")
    val update = Tri("تحديث", "Update", "Aktualisieren")
    val later = Tri("لاحقاً", "Later", "Später")
    val skip = Tri("تخطي هذا الإصدار", "Skip this version", "Version überspringen")
    val close = Tri("إغلاق", "Close", "Schließen")
    val settings = Tri("الإعدادات", "Settings", "Einstellungen")
    val reload = Tri("إعادة تحميل المواقيت", "Reload prayer times", "Gebetszeiten neu laden")
    val checkUpdate = Tri("فحص التحديث الآن", "Check for updates now", "Jetzt nach Updates suchen")
    val viewLog = Tri("عرض سجل الأخطاء", "View log", "Protokoll anzeigen")
    val clearLog = Tri("مسح السجل", "Clear log", "Protokoll löschen")
    val reset = Tri("إعادة الإعدادات الافتراضية", "Reset all settings", "Alle Einstellungen zurücksetzen")
    val upToDate = Tri("لا يوجد تحديث", "You are up to date", "Sie sind auf dem neuesten Stand")
    val done = Tri("تم", "Done", "Fertig")
    val lanOpen = Tri("افتح من متصفح الهاتف:", "Open on your phone:", "Auf dem Handy öffnen:")
    val privacy = Tri("لا يتم جمع أي بيانات. الإعدادات محفوظة على الجهاز فقط.", "No data is collected. Settings stay on this device.", "Es werden keine Daten erhoben. Einstellungen bleiben auf dem Gerät.")
}
