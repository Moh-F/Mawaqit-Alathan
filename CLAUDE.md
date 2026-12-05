# CLAUDE.md — Mawaqit Alathan (مواقيت الأذان)

> ذاكرة المشروع لـ Claude. اقرأها كاملة قبل أي عمل، وحدّثها في نهاية كل مهمة (انظر «قاعدة التحديث» بالأسفل).
> آخر تحديث: 2026-12-05 · الإصدار المنشور `v1.0.3` · آخر نشاط 2026-11-30
> 🗺️ **المرجع الشامل لكل التطبيقات:** `Moh-F/App-Template/docs/PROJECTS_OVERVIEW.md` (المصدر الوحيد). عند أي تغيير في هذا التطبيق (إصدار، ميزة، قرار، مشكلة مفتوحة) حدّث سطره هناك أيضاً بـ PR صغير على App-Template.

## قواعد العمل الثابتة (متفق عليها مع Moh)
- الرد دائماً بالعربية. الكود و commits و PRs بالإنجليزية، ونصوص الواجهة ar (أساسية، RTL) + en + de.
- يتبع مهارة `app-standards` (نسخة محدّثة منها في `Moh-F/Device-Agent/.claude/skills/app-standards/`)، خصوصاً `07-working-agreement.md`.
- لا تطلب ولا تعرض أي مفتاح أو كلمة مرور. الخطوات التي لا يستطيعها Claude → أوامر PowerShell جاهزة مع شكل النجاح.
- لا يوجد Android SDK في بيئة Claude: CI هو المترجم. ادفع، اقرأ السجل، أصلح. قل بوضوح ما اختُبر وما لم يُختبر.
- الإصدار تلقائي: ارفع `VERSION_NAME` + ملاحظات الإصدار في الـ PR، ادمج بعد نجاح CI، وتأكد أن Release نشر `vX.Y.Z`.
- كل خيار قابل للتعديل يُضاف إلى الـ Settings schema (`core/Settings.kt`): تعريف واحد يغذي لوحة التلفاز وصفحة الجوال.

## ما هو التطبيق
شاشة أوقات صلاة لـ Google TV / Android TV / Fire TV (Fire OS 6+)، **مرسومة بالكامل** من التطبيق (ليست WebView) وكل جزء قابل للتعديل:
التخطيط، الأحجام، الألوان، المسافات، الزوايا، الأرقام، اللغة، الثيمات. الأوقات من صفحة المسجد على mawaqit.net، والبديل الحساب عبر Aladhan + cache offline.
أول تطبيق حقيقي بُني بمهارة `app-standards` وجُرّب على Fire TV؛ دروسه أصبحت جزءاً من المهارة.

## التقنية والبنية
- Kotlin + Jetpack Compose. `com.mohdev.alathan` · `minSdk 24` · `targetSdk 35`. لا `java.time` (Fire OS 6 = API 25): استخدم `Calendar` / `android.icu`.
- `data/`: `PrayerParser` (يقرأ البيانات المضمّنة في صفحة mawaqit لعدم وجود API عام)، `PrayerRepository`، `NextPrayer`.
- `core/`: `Settings` (Schema)، `LanServer` (صفحة تحكم + سجل حي على LAN، معطلة افتراضياً)، `Updater`، `AppLog`، `Redact`، `Stats` (اللوحة المشتركة).
- `ui/`: `MainScreen`, `SettingsPanel`, `VersionRibbon`, `Root`.
- اختبارات: `PrayerParserTest`, `UpdaterRedactTest`. Workflows: `ci.yml`, `release.yml`.

## البناء والإصدار
- دمج في `main` يرفع `VERSION_NAME` في `gradle.properties` (+ `CHANGELOG.md`, `release_notes/`) → APK موقّع + `latest.json` → release `vX.Y.Z` تلقائياً.
- وسم يدوي ما زال يعمل (ينشئ draft)، وإعادة تشغيل يدوية متاحة (#14).
- الأسرار الأربعة موجودة. المستودع عام حتى يقرأ المحدّث الإصدارات بدون token.

## ما تم إنجازه (مختصر زمني)
- **11-26 → 11-27:** v1.0.0 الشاشة المرسومة + إعدادات حية + صفحة الجوال + التحديث الداخلي + حماية المستودع (LICENSE, SECURITY, CODEOWNERS, rulesets).
- **11-29:** إصلاح `compilerOptions` لـ jvmTarget؛ دمج 3 تحديثات Dependabot للـ actions.
- **11-30:** v1.0.2 اللوحة المشتركة (إحصاء مجهول قابل للإيقاف، رسائل، تحديث إجباري، حظر) + إصدار تلقائي بعد الدمج؛ v1.0.3 تقارير أخطاء + feature flags؛ إصلاح بناء الوسوم اليدوية.

## قرارات متفق عليها
- لا جمع بيانات افتراضياً بخلاف الإحصاء المجهول القابل للإيقاف من الإعدادات → System.
- صفحة الجوال/السجل على LAN معطلة افتراضياً.
- Dependabot: minor/patch فقط (major مثل AGP 9 / Kotlin 2.4 تفشل البناء).

## مفتوح / معروف
- 6 PRs من Dependabot مفتوحة (منها major: Compose BOM 2026.11، Kotlin 2.4 — لا تُدمج بدون قرار).
- إذا غيّرت mawaqit.net بنية الصفحة يسقط التطبيق للأوقات المحسوبة (السجل يوضح السبب).
- لا تغييرات منذ 11-30، بينما `Moh-F/Mawaqit-Home` ما زال يتطور. (اسأل Moh عن مستقبل هذا التطبيق قبل عمل كبير.)

## العلاقة بالتطبيقات الأخرى
- شقيق `Moh-F/Mawaqit-Home` (Launcher بصفحة mawaqit الحية، Java). اللوحة المشتركة في `Moh-F/FA-IPTV/dashboard`.

## قاعدة التحديث (إلزامية)
في نهاية كل مهمة/PR: حدّث «آخر تحديث» والإصدار، أضف سطراً في «ما تم إنجازه»، انقل أي قرار جديد إلى «قرارات متفق عليها»، وحدّث «مفتوح / معروف». التعديل ضمن نفس الـ PR.
