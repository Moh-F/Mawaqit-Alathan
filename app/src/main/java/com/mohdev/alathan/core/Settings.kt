// Copyright (c) 2026 Moh-F. All rights reserved. Proprietary source-available license, see LICENSE.
package com.mohdev.alathan.core

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import androidx.core.os.LocaleListCompat
import org.json.JSONObject
import com.mohdev.alathan.BuildConfig
import com.mohdev.alathan.data.PersonalOccasions
import com.mohdev.alathan.data.PhotoPolicy
import java.util.Locale

/** Schema: ONE definition drives the TV settings panel AND the phone/browser control page. */
sealed class Field(val key: String, val group: Tri, val label: Tri)
class FInt(key: String, group: Tri, label: Tri, val def: Int, val min: Int, val max: Int, val step: Int = 1, val unit: String = "") : Field(key, group, label)
class FBool(key: String, group: Tri, label: Tri, val def: Boolean) : Field(key, group, label)
class FColor(key: String, group: Tri, label: Tri, val def: String) : Field(key, group, label)
class FChoice(key: String, group: Tri, label: Tri, val def: String, val options: List<Pair<String, Tri>>) : Field(key, group, label)
class FText(key: String, group: Tri, label: Tri, val def: String, val maxLength: Int = 300) : Field(key, group, label)
class FEvents(key: String, group: Tri, label: Tri) : Field(key, group, label)

object Schema {
    // Opt-in example, not the default prayer source. Keep a fresh installation unconfigured.
    const val EXAMPLE_MOSQUE_URL = "https://mawaqit.net/ar/byty-saarbrucken-66115-germany"

    private val gContent = Tri("المحتوى", "Content", "Inhalt")
    private val gOccasions = Tri("المناسبات والعدّادات", "Occasions & countdowns", "Anlässe & Countdowns")
    private val gPhoto = Tri("خلفيات الصور", "Photo backgrounds", "Bildhintergründe")
    private val gWeather = Tri("الطقس", "Weather", "Wetter")
    private val gLayout = Tri("التخطيط والمسافات", "Layout & spacing", "Layout & Abstände")
    private val gSizes = Tri("أحجام الخطوط", "Font sizes", "Schriftgrößen")
    private val gColors = Tri("الألوان", "Colors", "Farben")
    private val gSystem = Tri("النظام", "System", "System")

    val presets = listOf(
        "oasis" to Tri("واحة · ليلي عصري", "Oasis · modern night", "Oase · moderne Nacht"),
        "sand" to Tri("رمال · دافئ", "Sand · warm", "Sand · warm"),
        "emerald" to Tri("زمردي", "Emerald", "Smaragd"),
        "night" to Tri("ليلي", "Night", "Nacht"),
        "gold" to Tri("ذهبي", "Black & gold", "Schwarz-Gold"),
        "light" to Tri("فاتح", "Light", "Hell"),
    )

    val fields: List<Field> = listOf(
        // Content
        FText("mosqueUrl", gContent, Tri("رابط المسجد على mawaqit.net", "Mosque page on mawaqit.net", "Moschee-Seite auf mawaqit.net"), ""),
        FBool("showSeconds", gContent, Tri("إظهار الثواني", "Show seconds", "Sekunden anzeigen"), true),
        FBool("showClock", gContent, Tri("إظهار الساعة", "Show clock", "Uhr anzeigen"), true),
        FBool("showMoon", gContent, Tri("إظهار مرحلة القمر التقريبية", "Show estimated moon phase", "Geschätzte Mondphase anzeigen"), true),
        FBool("showTimesStatus", gContent, Tri("إظهار مؤشر أونلاين عند تحديث المواقيت", "Show online indicator when times are fresh", "Online-Anzeige bei aktuellen Gebetszeiten"), false),
        FBool("showDeviceName", gContent, Tri("عرض طراز الجهاز محلياً", "Show device model locally", "Gerätemodell lokal anzeigen"), false),
        FBool("showHijri", gContent, Tri("إظهار التاريخ الهجري", "Show Hijri date", "Hidschri-Datum anzeigen"), true),
        FBool("showSunrise", gContent, Tri("إظهار الشروق", "Show sunrise", "Sonnenaufgang anzeigen"), true),
        FBool("showIqama", gContent, Tri("إظهار الإقامة", "Show iqama", "Iqama anzeigen"), true),
        FBool("showCountdown", gContent, Tri("إظهار العد التنازلي", "Show countdown", "Countdown anzeigen"), true),
        FBool("hour24", gContent, Tri("نظام 24 ساعة", "24-hour clock", "24-Stunden-Format"), true),
        FChoice("gregorianDateFormat", gContent, Tri("شكل التاريخ الميلادي", "Gregorian date format", "Gregorianisches Datumsformat"), "alternating",
            listOf("alternating" to Tri("تبديل تلقائي كل 10 ثوانٍ", "Alternate every 10 seconds", "Alle 10 Sekunden wechseln"),
                "long" to Tri("اليوم والشهر بالاسم", "Day and month names", "Wochentag und Monatsname"),
                "numeric" to Tri("اليوم والتاريخ الرقمي (21.12.2026)", "Weekday and numeric date (21.12.2026)", "Wochentag und Datum (21.12.2026)"))),
        FChoice("digits", gContent, Tri("شكل الأرقام", "Digits", "Ziffern"), "western",
            listOf("western" to Tri("0 1 2 3", "0 1 2 3", "0 1 2 3"), "arabic" to Tri("٠ ١ ٢ ٣", "٠ ١ ٢ ٣", "٠ ١ ٢ ٣"))),
        FChoice("fontWeight", gContent, Tri("سُمك الخط", "Font weight", "Schriftstärke"), "medium",
            listOf("normal" to Tri("عادي", "Normal", "Normal"), "medium" to Tri("متوسط", "Medium", "Mittel"), "bold" to Tri("عريض", "Bold", "Fett"))),

        // Optional weather — location entered by the user; no location permissions.
        FBool("showWeather", gWeather, Tri("إظهار الطقس (يرسل الموقع المدخل إلى Open-Meteo)", "Show weather (sends entered location to Open-Meteo)", "Wetter anzeigen (sendet eingegebenen Ort an Open-Meteo)"), false),
        FText("weatherLocation", gWeather, Tri("المدينة، رمز الدولة (مثال: Berlin, DE) أو خط العرض، خط الطول", "City, country code (e.g. Berlin, DE) or latitude, longitude", "Ort, Ländercode (z. B. Berlin, DE) oder Breitengrad, Längengrad"), ""),

        // Optional Tizen-style photos. Network access occurs only when enabled.
        FBool("photoEnabled", gPhoto, Tri("إظهار خلفية صور (بديل محلي عند تعذّر الاتصال)", "Photo backgrounds (local fallback for online sources)", "Bildhintergründe (lokale Alternative bei Online-Quellen)"), false),
        FChoice("photoSource", gPhoto, Tri("مصدر الصور", "Photo source", "Bildquelle"), "nature",
            listOf("nature" to Tri("الطبيعة (Wikimedia Commons)", "Nature (Wikimedia Commons)", "Natur (Wikimedia Commons)"),
                "islamic" to Tri("المساجد (Wikimedia Commons)", "Mosques (Wikimedia Commons)", "Moscheen (Wikimedia Commons)"),
                "links" to Tri("روابط الصور الخاصة", "Personal image links", "Eigene Bildlinks"))),
        FText("photoLinks", gPhoto, Tri("حتى 10 روابط صور HTTPS عامة، مفصولة بمسافة", "Up to 10 public HTTPS image URLs separated by spaces", "Bis zu 10 öffentliche HTTPS-Bildlinks, durch Leerzeichen getrennt"), "", PhotoPolicy.MAX_LINK_TEXT),
        FInt("photoMinutes", gPhoto, Tri("تبديل الصورة كل", "Change photo every", "Bildwechsel alle"), 30, 5, 720, 5, "min"),
        FInt("photoDim", gPhoto, Tri("تعتيم الصورة", "Photo dimming", "Bildabdunklung"), 55, 35, 85, 5, "%"),

        // Occasions (estimated civil Hijri dates) and exact mosque prayer counters.
        FBool("showOccasionStrip", gOccasions, Tri("إظهار شريط المناسبات والعدّادات", "Show occasions and countdowns", "Anlässe und Countdowns anzeigen"), true),
        FBool("occasion_ramadan", gOccasions, Tri("رمضان", "Ramadan", "Ramadan"), true),
        FBool("occasion_fitr", gOccasions, Tri("عيد الفطر", "Eid al-Fitr", "Fest des Fastenbrechens"), true),
        FBool("occasion_adha", gOccasions, Tri("عيد الأضحى", "Eid al-Adha", "Opferfest"), true),
        FBool("occasion_dhul10", gOccasions, Tri("العشر من ذي الحجة", "First ten days of Dhul Hijjah", "Erste zehn Tage des Dhul-Hiddscha"), true),
        FBool("occasion_arafah", gOccasions, Tri("يوم عرفة", "Day of Arafah", "Tag von Arafat"), true),
        FBool("occasion_hijriNewYear", gOccasions, Tri("رأس السنة الهجرية", "Hijri new year", "Islamisches Neujahr"), true),
        FBool("occasion_ashura", gOccasions, Tri("عاشوراء", "Ashura", "Aschura"), true),
        FBool("occasion_last10", gOccasions, Tri("العشر الأواخر من رمضان", "Last ten days of Ramadan", "Letzte zehn Tage des Ramadan"), true),
        FBool("occasion_whiteDays", gOccasions, Tri("الأيام البيض", "White days", "Weiße Tage"), true),
        FBool("showFajrCounter", gOccasions, Tri("عدّاد الفجر", "Fajr countdown", "Fadschr-Countdown"), true),
        FBool("showMaghribCounter", gOccasions, Tri("عدّاد المغرب", "Maghrib countdown", "Maghrib-Countdown"), true),
        FBool("prayerCountersRamadanOnly", gOccasions, Tri("عدادا الفجر والمغرب في رمضان فقط", "Fajr and Maghrib countdowns only in Ramadan", "Fadschr- und Maghrib-Countdown nur im Ramadan"), true),
        FInt("occasionWindow", gOccasions, Tri("إظهار المناسبات القريبة قبلها بـ", "Show upcoming occasions within", "Anlässe anzeigen innerhalb von"), 10, 1, 60, 1, "d"),
        FChoice("hijriCorrection", gOccasions, Tri("تصحيح التقويم الهجري التقديري", "Estimated Hijri calendar adjustment", "Korrektur des geschätzten Hidschri-Kalenders"), "auto",
            listOf("auto" to Tri("من المسجد إن توفر", "From mosque if available", "Von der Moschee, falls verfügbar")) +
                (-2..2).map { it.toString() to Tri(it.toString(), it.toString(), it.toString()) }),
        FChoice("ramadanMode", gOccasions, Tri("وضع عرض عدّاد الصيام", "Fasting countdown display", "Anzeige des Fasten-Countdowns"), "auto",
            listOf("auto" to Tri("تلقائي في رمضان (تقديري)", "Automatic in Ramadan (estimated)", "Automatisch im Ramadan (geschätzt)"),
                "on" to Tri("معاينة", "Preview", "Vorschau"), "off" to Tri("متوقف", "Off", "Aus"))),

        FEvents("personalOccasions", gOccasions, Tri("المناسبات الخاصة (بتوقيت الجهاز)", "Personal occasions (device local time)", "Eigene Anlässe (Gerätezeit)")),
        FBool("eveningReminders", gOccasions, Tri("التذكير على الشاشة مساء اليوم السابق", "On-screen reminders on the previous evening", "Erinnerungen am Vorabend auf dem Bildschirm"), true),
        FBool("remindPersonalOccasions", gOccasions, Tri("تذكير بالمناسبات الخاصة", "Remind about personal occasions", "An eigene Anlässe erinnern"), true),
        FBool("remindMondayThursday", gOccasions, Tri("تذكير مساء الأحد والأربعاء", "Sunday and Wednesday evening reminders", "Erinnerungen am Sonntag- und Mittwochabend"), false),

        // Layout
        FInt("boardScale", gLayout, Tri("تكبير واجهة العرض", "Board zoom", "Anzeigezoom"), 100, 60, 160, 5, "%"),
        FChoice("sunrisePosition", gLayout, Tri("موضع الشروق والجمعة", "Sunrise and Friday placement", "Position von Sonnenaufgang und Freitag"), "clock",
            listOf("clock" to Tri("بجانب الساعة", "Beside clock", "Neben der Uhr"),
                "header" to Tri("أعلى الشاشة", "In header", "Im Kopfbereich"),
                "cards" to Tri("الشروق مع الصلوات", "Sunrise with prayers", "Sonnenaufgang bei Gebeten"))),
        FChoice("weatherPosition", gLayout, Tri("موضع الطقس", "Weather placement", "Wetterposition"), "clock",
            listOf("clock" to Tri("مع الساعة", "With clock", "Bei der Uhr"), "bottom" to Tri("بعد الصلوات", "After prayers", "Nach Gebeten"))),
        FChoice("occasionPosition", gLayout, Tri("موضع المناسبات", "Occasions placement", "Position der Anlässe"), "auto",
            listOf("auto" to Tri("تلقائي", "Automatic", "Automatisch"), "header" to Tri("أعلى الشاشة", "In header", "Im Kopfbereich"), "bottom" to Tri("بعد الصلوات", "After prayers", "Nach Gebeten"))),
        FChoice("layout", gLayout, Tri("شكل العرض", "Prayer layout", "Gebetszeiten-Layout"), "auto",
            listOf("auto" to Tri("تلقائي حسب الشاشة", "Automatic (screen)", "Automatisch (Bildschirm)"), "row" to Tri("صف أفقي", "Row", "Reihe"), "column" to Tri("قائمة عمودية", "List", "Liste"), "grid" to Tri("شبكة", "Grid", "Raster"))),
        FChoice("headerAlign", gLayout, Tri("محاذاة الساعة", "Clock alignment", "Uhr-Ausrichtung"), "center",
            listOf("start" to Tri("بداية", "Start", "Anfang"), "center" to Tri("وسط", "Center", "Mitte"), "end" to Tri("نهاية", "End", "Ende"))),
        FInt("screenPad", gLayout, Tri("هامش الشاشة (Overscan)", "Screen margin (overscan)", "Bildschirmrand (Overscan)"), 48, 0, 200, 4, "dp"),
        FInt("headerGap", gLayout, Tri("مسافة بعد الساعة", "Space below clock", "Abstand unter der Uhr"), 24, 0, 160, 4, "dp"),
        FInt("cardGap", gLayout, Tri("المسافة بين البطاقات", "Gap between cards", "Abstand zwischen Karten"), 16, 0, 80, 2, "dp"),
        FInt("cardPad", gLayout, Tri("حشوة البطاقة", "Card padding", "Karten-Innenabstand"), 20, 0, 80, 2, "dp"),
        FInt("corner", gLayout, Tri("استدارة الزوايا", "Corner radius", "Eckenradius"), 24, 0, 80, 2, "dp"),
        FInt("cardHeight", gLayout, Tri("ارتفاع البطاقة (0 = تلقائي)", "Card height (0 = auto)", "Kartenhöhe (0 = auto)"), 0, 0, 500, 10, "dp"),

        // Sizes
        FChoice("boardFont", gSizes, Tri("خط النصوص", "Board text font", "Anzeigeschrift"), "tajawal",
            listOf("tajawal" to Tri("تجوال", "Tajawal", "Tajawal"), "amiri" to Tri("أميري", "Amiri", "Amiri"), "system" to Tri("خط النظام", "System font", "Systemschrift"))),
        FChoice("numberFont", gSizes, Tri("خط الأوقات والأرقام", "Time and number font", "Schrift für Zeiten und Zahlen"), "tajawal",
            listOf("tajawal" to Tri("تجوال", "Tajawal", "Tajawal"), "amiri" to Tri("أميري", "Amiri", "Amiri"), "system" to Tri("خط النظام", "System font", "Systemschrift"), "mono" to Tri("ثابت العرض", "Monospace", "Festbreitenschrift"))),
        FInt("moonScale", gSizes, Tri("حجم القمر", "Moon size", "Mondgröße"), 100, 40, 250, 10, "%"),
        FInt("moonGlow", gSizes, Tri("توهج القمر", "Moon glow", "Mondschein"), 45, 0, 100, 5, "%"),
        FInt("clockSize", gSizes, Tri("حجم الساعة", "Clock size", "Uhrgröße"), 180, 30, 320, 4, "sp"),
        FInt("dateSize", gSizes, Tri("حجم التاريخ", "Date size", "Datumsgröße"), 32, 12, 90, 2, "sp"),
        FInt("countdownSize", gSizes, Tri("حجم العد التنازلي", "Countdown size", "Countdown-Größe"), 48, 12, 140, 2, "sp"),
        FInt("nameSize", gSizes, Tri("حجم اسم الصلاة", "Prayer name size", "Gebetsname-Größe"), 34, 12, 120, 2, "sp"),
        FInt("timeSize", gSizes, Tri("حجم وقت الصلاة", "Prayer time size", "Gebetszeit-Größe"), 56, 14, 180, 2, "sp"),
        FInt("iqamaSize", gSizes, Tri("حجم الإقامة", "Iqama size", "Iqama-Größe"), 20, 10, 90, 2, "sp"),

        // Colors
        FChoice("preset", gColors, Tri("نمط جاهز (يغيّر الألوان)", "Preset (sets the colors)", "Vorlage (setzt Farben)"), "oasis", presets),
        FColor("bgColor", gColors, Tri("لون الخلفية 1", "Background 1", "Hintergrund 1"), "#081923"),
        FColor("bg2Color", gColors, Tri("لون الخلفية 2", "Background 2", "Hintergrund 2"), "#16333E"),
        FBool("bgGradient", gColors, Tri("تدرّج الخلفية", "Background gradient", "Hintergrundverlauf"), true),
        FBool("dynamicSky", gColors, Tri("خلفية متغيرة حسب أوقات المسجد", "Dynamic sky based on mosque prayer times", "Dynamischer Himmel nach Moscheezeiten"), false),
        FColor("cardColor", gColors, Tri("لون البطاقة", "Card color", "Kartenfarbe"), "#FFFFFF"),
        FInt("cardOpacity", gColors, Tri("شفافية البطاقة", "Card opacity", "Karten-Deckkraft"), 12, 0, 100, 2, "%"),
        FColor("textColor", gColors, Tri("لون النص", "Text color", "Textfarbe"), "#FFFFFF"),
        FColor("mutedColor", gColors, Tri("لون النص الثانوي", "Secondary text", "Sekundärtext"), "#B1C4CC"),
        FColor("accentColor", gColors, Tri("لون الصلاة القادمة", "Next prayer color", "Farbe nächstes Gebet"), "#EACD90"),
        FColor("passedColor", gColors, Tri("لون الصلوات الماضية", "Passed prayers color", "Farbe vergangene Gebete"), "#879FA9"),

        // System
        FChoice("language", gSystem, Tri("اللغة", "Language", "Sprache"), "system",
            listOf("system" to Tri("لغة النظام", "System", "System"), "ar" to Tri("العربية", "العربية", "العربية"), "en" to Tri("English", "English", "English"), "de" to Tri("Deutsch", "Deutsch", "Deutsch"))),
        FBool("showRibbon", gSystem, Tri("شريط رقم الإصدار", "Version ribbon", "Versionsband"), true),
        FBool("burnIn", gSystem, Tri("حماية الشاشة (تحريك الزخرفة فقط)", "Screen protection (decoration only)", "Bildschirmschutz (nur Dekoration)"), true),
        FBool("checkUpdates", gSystem, Tri("فحص التحديث عند التشغيل", "Check for updates on start", "Beim Start nach Updates suchen"), true),
        FChoice("updateMode", gSystem, Tri("نمط التحديث", "Update mode", "Update-Modus"), "prompt",
            listOf("prompt" to Tri("اسألني", "Ask me", "Nachfragen"), "auto" to Tri("نزّل تلقائياً ثم اسأل", "Auto-download, then ask", "Auto-Download, dann fragen"))),
        FBool("lanServer", gSystem, Tri("التحكم من الهاتف وسجل الأخطاء (الشبكة المحلية)", "Phone control & log viewer (LAN)", "Handy-Steuerung & Log (LAN)"), false),
        FBool("stats", gSystem, Tri("إحصاءات مجهولة وتقارير الأخطاء (بدون بيانات شخصية)", "Anonymous statistics and error reports (no personal data)", "Anonyme Statistik und Fehlerberichte (keine persönlichen Daten)"), true),
    ).filterNot { BuildConfig.DEBUG && it.key in setOf("checkUpdates", "updateMode", "stats") }

    private val byKey = fields.associateBy { it.key }
    fun get(key: String): Field? = byKey[key]

    fun default(f: Field): String = when (f) {
        is FInt -> f.def.toString()
        is FBool -> f.def.toString()
        is FColor -> f.def
        is FChoice -> f.def
        is FText -> f.def
        is FEvents -> "[]"
    }

    /** Returns a valid value or null if the input must be rejected. */
    fun sanitize(f: Field, raw: String): String? = when (f) {
        is FInt -> raw.toIntOrNull()?.coerceIn(f.min, f.max)?.toString()
        is FBool -> if (raw == "true" || raw == "false") raw else null
        is FColor -> if (Regex("^#[0-9a-fA-F]{6}$").matches(raw)) raw.uppercase() else null
        is FChoice -> if (f.options.any { it.first == raw }) raw else null
        is FText -> raw.take(f.maxLength)
        is FEvents -> PersonalOccasions.decode(raw)?.let { PersonalOccasions.encode(it) }
    }

    /** Color palette the TV remote cycles through (any hex is possible from the phone page). */
    val palette = listOf(
        "#081923", "#16333E", "#EACD90", "#B1C4CC", "#879FA9", "#FFFFFF", "#000000", "#06231B", "#0B3D2E", "#0F172A", "#1E293B", "#E8C766", "#F59E0B",
        "#10B981", "#34D399", "#38BDF8", "#818CF8", "#F472B6", "#EF4444", "#9FBFB3", "#6F8F83",
    )

    val presetColors: Map<String, Map<String, String>> = mapOf(
        "oasis" to mapOf("bgColor" to "#081923", "bg2Color" to "#16333E", "cardColor" to "#FFFFFF", "textColor" to "#FFFFFF", "mutedColor" to "#B1C4CC", "accentColor" to "#EACD90", "passedColor" to "#879FA9"),
        "sand" to mapOf("bgColor" to "#211B20", "bg2Color" to "#523F36", "cardColor" to "#FFFFFF", "textColor" to "#FFF7EE", "mutedColor" to "#D4C0B0", "accentColor" to "#F5C78B", "passedColor" to "#AB9D91"),
        "emerald" to mapOf("bgColor" to "#06231B", "bg2Color" to "#0B3D2E", "cardColor" to "#FFFFFF", "textColor" to "#FFFFFF", "mutedColor" to "#9FBFB3", "accentColor" to "#E8C766", "passedColor" to "#6F8F83"),
        "night" to mapOf("bgColor" to "#0B1020", "bg2Color" to "#1B2440", "cardColor" to "#FFFFFF", "textColor" to "#F1F5F9", "mutedColor" to "#94A3B8", "accentColor" to "#38BDF8", "passedColor" to "#64748B"),
        "gold" to mapOf("bgColor" to "#000000", "bg2Color" to "#1A1405", "cardColor" to "#E8C766", "textColor" to "#F5E6B3", "mutedColor" to "#A8924A", "accentColor" to "#FFD54A", "passedColor" to "#7A6A33"),
        "light" to mapOf("bgColor" to "#F8FAFC", "bg2Color" to "#E2E8F0", "cardColor" to "#0F172A", "textColor" to "#0F172A", "mutedColor" to "#475569", "accentColor" to "#047857", "passedColor" to "#94A3B8"),
    )
}

object Settings {
    private lateinit var prefs: SharedPreferences
    val values = mutableStateMapOf<String, String>()

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
        for (f in Schema.fields) {
            val stored = prefs.getString(f.key, null)
            values[f.key] = stored?.let { Schema.sanitize(f, it) } ?: Schema.default(f)
        }
    }

    fun str(key: String): String = values[key] ?: Schema.get(key)?.let { Schema.default(it) } ?: ""
    fun int(key: String): Int = str(key).toIntOrNull() ?: 0
    fun bool(key: String): Boolean = str(key) == "true"
    fun color(key: String): Color {
        val h = str(key).removePrefix("#")
        val v = h.toLongOrNull(16) ?: 0L
        return Color((0xFF000000L or v).toInt())
    }

    /** Effective UI language: ar / en / de. */
    fun lang(): String {
        val s = str("language")
        if (s == "ar" || s == "en" || s == "de") return s
        val l = Locale.getDefault().language
        return if (l == "ar" || l == "de") l else "en"
    }

    /** Validates and stores. Returns true if accepted. */
    fun set(key: String, raw: String, fromSystem: Boolean = false): Boolean {
        val f = Schema.get(key) ?: return false
        val v = Schema.sanitize(f, raw) ?: return false
        if (values[key] == v && key != "preset") return true
        if (f is FEvents) {
            // Validate newly entered wall-clock times in the device's timezone.
            // Existing entries survive timezone changes; a skipped local hour never gets a guessed target.
            val previous = PersonalOccasions.decode(values[key] ?: "[]").orEmpty().associateBy { it.id }
            val edited = PersonalOccasions.decode(v) ?: return false
            if (edited.any { previous[it.id]?.dateTime != it.dateTime && PersonalOccasions.target(it.dateTime) == null }) return false
        }
        values[key] = v
        prefs.edit().putString(key, v).apply()
        when (key) {
            "preset" -> {
                Schema.presetColors[v]?.forEach { (k, c) -> set(k, c) }
                set("dynamicSky", "false")
                set("bgGradient", "true")
            }
            "language" -> if (!fromSystem) applyLocale()
        }
        return true
    }

    /** The system per-app language picker wins: mirror it into our setting without re-applying. */
    fun syncFromSystem() {
        val cur = AppCompatDelegate.getApplicationLocales()
        val l = if (cur.isEmpty) "system" else cur[0]?.language ?: "system"
        val v = if (l == "ar" || l == "en" || l == "de") l else "system"
        set("language", v, fromSystem = true)
    }

    fun applyLocale() {
        val tag = str("language")
        val list = if (tag == "system") LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)
        AppCompatDelegate.setApplicationLocales(list)
    }

    fun resetAll() {
        for (f in Schema.fields) set(f.key, Schema.default(f))
    }

    fun toJson(): JSONObject = JSONObject().also { o -> Schema.fields.forEach { o.put(it.key, str(it.key)) } }

    /** Applies the keys present in [o]; unknown keys and invalid values are ignored. Returns the number applied. */
    fun applyJson(o: JSONObject): Int {
        var n = 0
        for (k in o.keys()) {
            if (set(k, o.opt(k)?.toString() ?: continue)) n++
        }
        return n
    }

    /** JSON description of the schema for the browser control page. */
    fun schemaJson(): String {
        val arr = org.json.JSONArray()
        for (f in Schema.fields) {
            val o = JSONObject()
            o.put("key", f.key)
            o.put("group", triJson(f.group))
            o.put("label", triJson(f.label))
            when (f) {
                is FInt -> { o.put("type", "int"); o.put("min", f.min); o.put("max", f.max); o.put("step", f.step); o.put("unit", f.unit) }
                is FBool -> o.put("type", "bool")
                is FColor -> o.put("type", "color")
                is FText -> { o.put("type", "text"); o.put("maxLength", f.maxLength) }
                is FEvents -> { o.put("type", "events"); o.put("maxEvents", PersonalOccasions.MAX_EVENTS); o.put("maxTitle", PersonalOccasions.MAX_TITLE) }
                is FChoice -> {
                    o.put("type", "choice")
                    val opts = org.json.JSONArray()
                    f.options.forEach { (k, t) -> opts.put(JSONObject().put("value", k).put("label", triJson(t))) }
                    o.put("options", opts)
                }
            }
            arr.put(o)
        }
        return arr.toString()
    }

    private fun triJson(t: Tri) = JSONObject().put("ar", t.ar).put("en", t.en).put("de", t.de)
}
