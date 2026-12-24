# CLAUDE.md — Mawaqit Alathan (مواقيت الأذان)

> ذاكرة المشروع لـ Claude. اقرأها كاملة قبل أي عمل، وحدّثها في نهاية كل مهمة (انظر «قاعدة التحديث» بالأسفل).
> آخر تحديث: 2026-12-24 · نسخة الاختبار المرجعية `1.0.4-test (92)` · آخر نشاط 2026-12-24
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
التخطيط، الأحجام، الألوان، المسافات، الزوايا، الأرقام، اللغة، الثيمات. الأوقات من صفحة المسجد على mawaqit.net، مع cache offline لنفس المسجد والتاريخ فقط، دون أي بديل حسابي.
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

- **12-20 (PR #19، مسودة):** الطقس اختياري من Open-Meteo، بإدخال المدينة/الدولة أو الإحداثيات يدوياً، وتوقعات ثلاثة أيام. لا تغيير في مصدر المواقيت أو إصدار التطبيق.

- **12-20 (PR #19، مسودة):** تقويم هجري مدني تقديري موحّد مع Tizen، تصحيح المسجد أو ±2 يدوياً، شريط مناسبات وعدادات الفجر والمغرب والإفطار؛ الإمساك فقط عندما يوفّر المسجد الإزاحة. التحقق من المسجد والتاريخ قبل عرض أي صف، دون تغيير أوقات الصلاة.

- **12-20 (PR #19، مسودة):** مناسبات خاصة (حتى 20) بعدّاد محلي، محرّر إضافة/تعديل/حذف/تعطيل في التطبيق وصفحة التحكم المحلية، تذكير مسائي على الشاشة من مغرب المسجد +5 دقائق حتى +4 ساعات، مرة واحدة لكل مناسبة في اليوم. تأكيد قبل إعادة ضبط الإعدادات والمناسبات الخاصة. لا أذونات/إشعارات أو تشغيل في الخلفية.

- **12-20 (PR #19، مسودة):** خلفيات صور اختيارية من Wikimedia Commons (طبيعة ومساجد بتراخيص CC BY/CC BY-SA/CC0 قابلة للتحقق) وروابط HTTPS عامة خاصة، تبديل 5–720 دقيقة، تعتيم 35–85%، زر تحديث في التطبيق وLAN، تخزين صورة واحدة مع بيانات نسبها وفك ترميز محدود الذاكرة، تنزيل واحد في كل مرة وإلغاء الطلبات عند تبديل الإعدادات؛ عودة لخلفية السماء عند عدم وجود صورة. لم ننسخ مصدر Bing غير الموثق للترخيص.

- **12-20 (PR #19، مسودة):** مطابقة بصرية إضافية مع Tizen: Tajawal وAmiri (عادي/عريض) مطابقان للأصول الأصلية ومرخّصان OFL 1.1؛ ملفات الترخيص داخل APK ويمكن قراءتها في الإعدادات. اختيار مستقل لخط النص والأرقام، تكبير 60–160% مع ملاءمة تلقائية للشاشة، قياس فعلي للنص قبل عرضه لمنع قصّ الأوقات، بطاقات تتوزّع على صفوف عند الحاجة دون تمرير أفقي، وخيارات موضع الشروق والجمعة والطقس والمناسبات وحجم القمر وتوهجه وإظهار الساعة. الشروق في موضع واحد لصف اليوم مع الاحتفاظ به في صف الغد، دون تعديل الحسابات أو مصادر المواقيت. اختبارات وحدة لسياسة التخطيط؛ يلزم فحص الأجهزة والريموت والقياسات بصرياً.

- **12-21 (PR #19، مسودة):** تعريف APK تجريبي مستقل `com.mohdev.alathan.test` بتسمية Test و`-test`، قابل للتثبيت بجانب الإصدار المنشور دون مسح بياناته. تعطيل التحديث المباشر من القناة الإنتاجية وإرسال الإحصاءات وتقارير الأعطال ولوحة التحكم البعيدة في Debug فقط؛ إعدادات الاختبار محلية ومنفصلة. توقيع Debug من CI ليس بالضرورة ثابتاً بين التشغيلات؛ للبناء المتكرر دون فقدان بيانات الاختبار استخدم نفس مفتاح debug المحلي/الموثوق. لا تغيير لحزمة Release أو توقيعها أو مواقيت المسجد. اختبار فعلي مطلوب.

- **12-21 (PR #19، اختبار هاتف):** تم التحقق من صفحة المسجد الحية: `screen-payload` بدلاً من `confData` الحرفي، وصفا اليوم والغد من التقويم يتطابقان مع عرض الصفحة. نقل قارئ الصيغة من Tizen، مع قراءة مفاتيح الصيغة عند الحاجة من ملفات JS المشار إليها في الصفحة نفسها فقط؛ لا أوقات احتياطية أو مصدر آخر. التحديث فور إغلاق الإعدادات، زر جلب قرب الرابط وحالات خطأ محددة، تسلسل الطلبات مع منع نشر نتيجة مسجد قديم. الطقس: إصلاح البحث اللاتيني عند واجهة عربية وإضافة نتائج يختار منها المستخدم، حفظ اسم المدينة مع إحداثياتها، دون GPS أو اختيار عشوائي. الحفاظ على مساحة النظام الآمنة في الهواتف. اختبارات الوحدة لصفوف التقويم الجديدة، الاسم العربي، تغيّر الصيغة، وحدود الملفات، والبحث. التحقق على الهاتف بعد إعادة البناء مطلوب.

- **12-21 (PR #19، اختبار هاتف):** رفض Android تحديث APK التجريبي بسبب اختلاف التوقيع. أضيف توقيع CI اختياري ثابت لمعرّف الاختبار فقط باستخدام مفتاح PKCS12 مستقل وأسرار منفصلة عن الإنتاج، واسم artifact يميّز stable/ephemeral وتقرير بصمة الشهادة. يلزم من Moh إنشاء المفتاح الخاص وإعداد السرّين مرة واحدة، ثم تثبيت نسخة stable بعد موافقته على إزالة النسخة التجريبية القديمة فقط عند الضرورة. أضيف مثال مسجد بيتي في Saarbrücken (تلميح وزر في الإعدادات) دون اختيار افتراضي فعلي؛ تأكيد قبل استبدال مسجد محفوظ. لا تغيير لمصدر المواقيت أو التوقيع الإنتاجي.

- **12-21 (PR #19، توقيع الاختبار):** نجح بناء CI #75 بالتوقيع المؤقت قبل إعداد الأسرار. أنشأ Moh مفتاح اختبار PKCS12 خاصاً به على Windows، وأكّد نجاح إضافة سرّي GitHub Actions المخصصين. يلزم بناء جديد للتحقق من التوقيع الثابت وبصمة الشهادة، ثم اختبار التثبيت والتحديث على الهاتف. لا تُسجّل قيم الأسرار ولا يُستخدم مفتاح الإنتاج.

- **12-21 (PR #19، CI #76):** نجح التجميع والاختبارات؛ فشل فك Base64 لاختبار المفتاح قبل بدء التوقيع. معالجة محارف الفراغ ونهايات الأسطر (Windows PowerShell) مع رفض Base64 غير الصالح وعدم طباعة الأسرار؛ إعادة التشغيل بالمفتاح نفسه.

- **12-21 (PR #19، CI #77):** بقي خطأ فك Base64 بعد إزالة الفراغات. أعاد Moh رفع المفتاح نفسه بإرسال ASCII ‎مباشر إلى stdin الخاص بـ gh، وأكد ExitCode 0. أضيف فحص مسبق سري لصيغة المفتاح وكلمة المرور والاسم المستعار قبل بدء Gradle، دون عرض بيانات المفتاح. التحقق من الشهادة والتثبيت الفعلي ما زال مطلوباً.

- **12-21 (PR #19، اختبار هاتف):** فشل CI #78 في فحص صيغة Base64 بعد إعادة رفع السر. وقّع Moh APK رقم 75 محلياً بمفتاح الاختبار نفسه؛ نجح apksigner (v2/v3، RSA 3072) وأكد تثبيت التطبيق وظهور مواقيت المسجد ومدينة الطقس. بصمة شهادة الاختبار العامة SHA-256: `a40dee9ed075d1aa3c6bb7683016e76da1d7f950f72da6f5e00ee4e8d080f3ee`. مقارنة المواقيت مع صف المسجد، اختبار دون إنترنت، تحديث APK مع الاحتفاظ بالإعدادات، واختبار التلفاز ما زالت مطلوبة. أتيح ملف CI موسوم `local-signing-required` لإعادة توقيعه محلياً عند فشل التوقيع الآلي؛ تبقى نتيجة CI فاشلة بوضوح في هذه الحالة، ولا يُنشَر الملف تحت اسم stable، ولا تُستخدم مفاتيح الإنتاج.

- **12-21 (PR #19، اختبار 79):** أكد Moh نجاح تحديث 75→79 بالتوقيع المحلي وبقاء الإعدادات، تطابق جميع المواقيت مع صفحة المسجد، حفظ صف اليوم أثناء الانقطاع واستعادة الجلب تلقائياً؛ لاحظ اختلاف مؤشر الحالة عن Tizen. طُبّقت حالات واضحة: أخضر أونلاين اختياري، تحذير أحمر دائم عند استخدام صف اليوم المحفوظ أو عدم توفر الصف الصحيح، دون تسمية اليوم الصحيح «بيانات قديمة». رصد الشبكة الافتراضية عبر إذن ACCESS_NETWORK_STATE الموجود دون صلاحيات إضافية، إعادة الجلب عندما تعود، والحد الزمني 3 ساعات كما في Tizen. دون تغيير مصدر المواقيت أو افتراض تشغيل صوت الأذان في تطبيق اللوحة. يلزم اختبار الحالة الجديدة ميدانياً.

## قرارات متفق عليها
- لا جمع بيانات افتراضياً بخلاف الإحصاء المجهول القابل للإيقاف من الإعدادات → System.
- صفحة الجوال/السجل على LAN معطلة افتراضياً.
- الطقس معطل افتراضياً، دون GPS أو تحديد موقع عبر IP؛ بيانات الطقس منفصلة عن أوقات الصلاة، والمدينة المحددة تُرسل إلى Open-Meteo عند تفعيل الطقس. أكد Moh أن التطبيق مجاني بالكامل دون رسوم أو اشتراكات؛ مراجعة بقية شروط المزود قبل النشر.
- المناسبات الهجرية تقديرية (ليست إعلان رؤية الهلال)، والإمساك إزاحة من المسجد فقط إن توفرت، لا يُحسب وقت صلاة بديل.
- خلفيات الصور معطلة افتراضياً؛ لا طلبات صور أو تغيير لمصدر المواقيت عند تعطيلها. الروابط الخاصة لا تُرسل إلى Wikimedia، ولا تُسجّل في سجل الأخطاء؛ مسؤولية إذن استخدامها للمستخدم. بيانات نسب Commons ظاهرة مع رابط الملف والترخيص.
- المناسبات الخاصة محفوظة محلياً بتوقيت الجهاز ولا تُرسل إلى مصادر الطقس أو المواقيت أو الإحصاء. تظهر أيضاً في التحكم المحلي الاختياري المؤمّن برمز LAN. التذكير أمامي فقط ويستخدم صف المغرب المطابق للمسجد والتاريخ.
- Dependabot: minor/patch فقط (major مثل AGP 9 / Kotlin 2.4 تفشل البناء).

## مفتوح / معروف
- 6 PRs من Dependabot مفتوحة (منها major: Compose BOM 2026.11، Kotlin 2.4 — لا تُدمج بدون قرار).
- إذا غيّرت mawaqit.net بنية الصفحة تستخدم الأوقات المحفوظة لنفس المسجد والتاريخ فقط، وإلا تظهر حالة عدم توفر البيانات.
- PR #19 مسودة لنقل واجهة Tizen؛ اختبار الأجهزة الفعلية ومراجعة شروط Open-Meteo قبل النشر لازمان؛ اختبار محرّر المناسبات والتذكير على التلفاز والهاتف ما زال مطلوباً، بينما `Moh-F/Mawaqit-Home` ما زال يتطور. (اسأل Moh عن مستقبل هذا التطبيق قبل عمل كبير.)

## العلاقة بالتطبيقات الأخرى
- شقيق `Moh-F/Mawaqit-Home` (Launcher بصفحة mawaqit الحية، Java). اللوحة المشتركة في `Moh-F/FA-IPTV/dashboard`.

## قاعدة التحديث (إلزامية)
في نهاية كل مهمة/PR: حدّث «آخر تحديث» والإصدار، أضف سطراً في «ما تم إنجازه»، انقل أي قرار جديد إلى «قرارات متفق عليها»، وحدّث «مفتوح / معروف». التعديل ضمن نفس الـ PR.


### 2026-12-21 — Google TV build 80 feedback
- Build 80 installed, but not accepted visually or functionally on Google TV. Draft PR #19 remains unmerged. Reworked the landscape board using bounded height, stable clock geometry, centered device model, compact counters and explicit menu editors. Modern Oasis/Sand presets; previous saved source and custom settings retained. Version visibility respected in test and release. Mosque display date uses MAWAQIT's documented Kuwaiti calendar and optional forced day; verification on the real mosque page still required. Commons retry/diagnostics and smaller thumbnails added; real photo retrieval and remote keyboard/navigation require device testing. No new prayer source or release.


### 2026-12-21 — Build 82 device screenshot
- Updated test package from 80 to 82 with persistent owner test signature; visual acceptance failed (detached seconds, duplicate name, weaker weather and background retrieval). Reworked TV clock as one LTR annotated text, centered calendar hierarchy, complete bounded weather card, compact occasion row and darker readable prayer cards; kept prayer source and requested settings persisted. Added two original AI-generated local fallback backgrounds (fictional mosque / landscape), separate credits and provider failure codes. Verified Commons category plus search fallback without loosening license checks. Device tests including live photo retrieval pending; PR remains draft.


### 2026-12-21 — Commons device log follow-up
- Generic legacy photo log shows no eligible images, not proof of network failure or the precise rejection criterion. Exact reviewed Commons seed titles are tried on initial fetch; discovery remains available and metadata/licenses are verified live. Added response-shape handling, narrow known-host URL normalization, bounded original fallback and rejection-count diagnostics without logging URLs. Original local fallback remains available. No prayer-source/signature changes, draft PR #19; verify TV download and visual acceptance before merge.


### 2026-12-21 — Wikimedia root cause confirmed
- Both raw Commons API responses supplied by Moh (10 search results and 1 exact title) contain valid credits and thumbnails on Wikimedia's official new `thumb.wikimedia.org` domain. Previous host policy accepted only `upload.wikimedia.org`. Updated shared exact allowlist for candidate selection, downloads/redirects and cache; originals stay restricted to the original host. Added regression fixtures from the public metadata and deceptive-host tests. No prayer source, settings, signing, production release or other project changes. Device validation still required; draft PR #19 remains unmerged.


### 2026-12-21 — Build 85 photo success and visual polish
- User screenshot confirms direct Commons photo and license visible on Google TV; overall appearance improved. Arabic app name, centered device/online stack and full-width saved warning, three-mode Gregorian date (default alternating every 10 seconds), automatic occasion placement below prayer tiles, full weather weekday labels and observed refresh time, city-timezone-aware forecast, translucent bottom-left photo credits. Explicit header occasion choice remains available. No prayer/iqama source changes; Tizen screenshot shows different iqama values despite equal adhan minutes, so compare with actual mosque page separately. Verify TV/phone, remote navigation and rotation; PR #19 remains draft.


### 2026-12-22 — Adaptive UI foundation stage 1 (isolated candidate)
- Emulator lab baseline: Android 17 phone, multiple portrait/landscape logical widths, Android TV API 25. Added pure window classification, explicit TV distinction, automatic prayer layout default and balanced adaptive rows, preserving stored explicit layout choices; focused unit-test coverage. No source, signing, production version or prayer scheduling changes. This is an isolated candidate based on build 87; CI and visual/device acceptance pending. Focus visibility, first launch and version ribbon geometry remain follow-up tasks. See `docs/ADAPTIVE_UI_BASELINE.md`.

- Test 88 CI first attempt: Kotlin compilation failed because `maxWidth` was referenced inside a nested Compose `Column` scope. Capture the width in the outer `BoxWithConstraints` scope; rerun CI. Visual acceptance and signing remain pending.

- Test 89: compilation, tests and lint passed; signing failed on first run and retry. Owner matched the existing test certificate with build 87 and updated the test Base64 secret; queue a new workflow to verify. No visual acceptance yet.

- Test 90: code/tests/lint succeeded, but the fresh workflow still rejected Base64. Owner re-uploaded the same verified key using raw ASCII stdin without PowerShell pipeline encoding. Verify again with fresh CI; local signing is a parallel test path.

- 2026-12-23: Owner confirmed Test 90 in-place update and visual baseline for six simulated window/device profiles. Stage 2 candidate separates compact header/ribbon from scroll content, adds visible settings focus, suppresses unconfigured weather placeholder, and adds bounded single-row tablet min-height plus viewport distribution. Unit test added; CI and visual/remote/stress acceptance pending. See docs/ADAPTIVE_UI_BASELINE.md. Test 91 signing still rejected Base64; local signing remains available.

- 2026-12-24: Test 92 signed locally and visually checked across seven simulated profiles. TV dashboard/settings focus verified; remote Back failed but injected ADB Back succeeded including keyboard/editor; real remote pending. Compact ribbon clipped and viewport too small. Stage 3 candidate uses shared smaller seconds on portrait, measured horizontal compact version label, adaptive default spacing/card heights and larger tablet labels. Non-default geometry, prayer source and signing remain unchanged. Unit/visual tests and physical devices pending.
