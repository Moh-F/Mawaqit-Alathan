# Android dashboard device acceptance

Run the latest successful **PR #19 CI** workflow, then download the
`Mawaqit-Alathan-test-<run number>-stable` artifact and extract its APK.
An `-ephemeral` artifact uses a temporary CI debug key and is not suitable for
repeated in-place updates. Existing runs before this change have no suffix.

## Isolation and installation

- Test package: `com.mohdev.alathan.test`, version name `1.0.4-test`.
- Production package: `com.mohdev.alathan` (unchanged).
- The test instance has its own settings/cache. Enter the exact Mawaqit mosque-page URL
  manually, or explicitly select the Byty Mosque – Saarbrücken example in the settings.
  The initial mosque setting remains empty. Replacing an existing mosque with the
  example requires confirmation. Do not copy private preferences or uninstall production.
- Production update checks, production analytics, remote crash reports and remote
  developer controls are disabled in this build. Local diagnostics and the optional
  LAN settings panel remain available. Weather/photos remain opt-in.
- GitHub-hosted debug signing keys can differ between runs. For stable CI signing,
  configure the separate test key described below. An existing ephemeral install
  normally requires a one-time removal of **only the test app**, with explicit user
  approval and loss of that test app’s local data. Never remove production.
- Check the signing mode and SHA-256 certificate fingerprint in `test-signing.txt`
  across successive stable artifacts; the certificate, not the APK file hash, must match.

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb devices -l
# Set the serial shown for the intended test device:
$device = "DEVICE_SERIAL"
& $adb -s $device shell getprop ro.product.model
# Point to the extracted APK from the latest successful test artifact:
$apk = "$env:USERPROFILE\Downloads\Mawaqit-Alathan-test\app-debug.apk"
& $adb -s $device install -r $apk
& $adb -s $device shell dumpsys package com.mohdev.alathan.test |
    Select-String "versionCode=|versionName=|lastUpdateTime="
& $adb -s $device shell am start -n com.mohdev.alathan.test/com.mohdev.alathan.MainActivity
```

## Acceptance per target device

- [ ] Existing production installation is unchanged; test app can launch separately.
- [ ] Choose the mosque page and compare every displayed time and iqama directly
  against that mosque's current dated row. Do not use any other prayer-time source.
- [ ] Check 24-hour/12-hour format, Arabic/Western digits, RTL/LTR (Arabic, English, German).
- [ ] Check Tajawal, Amiri, and system/monospace number fonts.
- [ ] Check default/60%/160% zoom, prayer row/grid/list, sunrise and Friday positions,
  moon visibility, weather/occasion placement and next-prayer highlight.
- [ ] No clipped prayer times, overlapping cards, unusable settings or missed D-pad access.
- [ ] Disconnect the internet; exact cached mosque/date rows only, with stale state.
  Reconnect and verify recovery. Change to a different mosque and confirm no reuse
  of the previous mosque's times.
- [ ] Close/reopen and reboot; verify test preferences retained (when no reinstall).
- [ ] Record model, Android API, build number, screenshot and observations.

Target initial order: phone, UHD Google TV Stick, Homatics Box R 4K Plus.
Fire TV/Fire OS and tablet still require real-device verification; passing CI
alone is not evidence that these device checks have passed.

## One-time persistent test signing (repository owner)

Use a new private key solely for the **test** package. Never reuse the production
keystore or its secrets, never commit it, and keep an encrypted offline backup.
Run on the trusted Windows build PC (Java 17 and authenticated GitHub CLI required):

```powershell
$repo = "Moh-F/Mawaqit-Alathan"
$ks = Join-Path $env:USERPROFILE ".android\mawaqit-alathan-test.p12"
New-Item -ItemType Directory -Force (Split-Path $ks) | Out-Null
if (Test-Path $ks) { throw "Test keystore already exists. Reuse it; do not replace it." }
keytool -genkeypair -storetype PKCS12 -keystore $ks -alias alathan-test -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Mawaqit Alathan Test"
if ($LASTEXITCODE -ne 0) { throw "Key generation failed." }
[Convert]::ToBase64String([IO.File]::ReadAllBytes($ks)) | gh secret set ALATHAN_TEST_KEYSTORE_B64 -R $repo
if ($LASTEXITCODE -ne 0) { throw "Key secret upload failed." }
gh secret set ALATHAN_TEST_KEYSTORE_PASSWORD -R $repo
if ($LASTEXITCODE -ne 0) { throw "Password secret upload failed." }
```

Enter the password locally when prompted, and enter the same password for the
GitHub secret. Never send the password or keystore through chat. If GitHub CLI is
not available, use repository Settings → Secrets and variables → Actions to add
the two secrets privately. Do not expose the base64 data in screenshots/logs.
After configuration, rerun a CI run containing this workflow. Confirm the
artifact ends in `-stable`, verify the certificate information, then install it.
An ensuing newer stable run must show the same certificate SHA-256 and install
without uninstalling the test app. Record both builds and retained settings.
Fork PRs use ephemeral signing; same-repository CI can access the test secrets, so
only trusted code should run with them. A configured but invalid key fails the automatic signing check. A clearly labeled
`-local-signing-required` APK is made available only as input for local signing;
CI remains failed and this APK must not be installed directly over a stable test
installation. Release signing is unchanged.


## Local signing fallback (existing owner test key)

The locally re-signed build 75 was verified and installed on the phone; prayer
and weather data displayed. Keep the existing key: do not generate another one.
Its public certificate SHA-256 is
`a40dee9ed075d1aa3c6bb7683016e76da1d7f950f72da6f5e00ee4e8d080f3ee`.
Download the newer `-local-signing-required` artifact (or a legacy `-ephemeral`
artifact if required), and locally sign its `app-debug.apk` using SDK apksigner:

```powershell
$ks = "$env:USERPROFILE\.android\mawaqit-alathan-test.p12"
$apksigner = "$env:LOCALAPPDATA\Android\Sdk\build-tools\36.0.0\apksigner.bat"
& $apksigner sign --ks $ks --ks-type PKCS12 --ks-key-alias alathan-test --out $stableApk $debugApk
& $apksigner verify --verbose --print-certs $stableApk
```

Set `$debugApk` to the downloaded debug APK and `$stableApk` to a new output
file path. Enter the key password locally. Verify that the certificate SHA-256
matches the known fingerprint above, and that the package is
`com.mohdev.alathan.test`. Install as an **update**, without uninstalling the
existing app. The mosque URL, weather city, and other settings must remain.


## Google TV redesign acceptance (next test build)

- Build 80 installed successfully, but failed visual/remote acceptance. Keep PR in draft.
- At 720p/1080p/4K, check that all prayer cards and iqama values are visible without scrolling, the clock stays in place across seconds/minutes, device name is centered at the top, and version can be hidden even in the test build.
- In Settings, open categories using remote OK. Edit mosque URL/city in a dialog, save/cancel or use keyboard Done; keyboard must close. Increase and decrease photo interval and dimming with explicit controls, save and reopen to verify persistence. Check Back returns to the category list.
- Verify exact Hijri date against the live mosque page; the Kuwaiti arithmetic with mosque correction and optional forced day 30 is used for the displayed date; occasions remain estimates. Do not treat unknown metadata or manual corrections as confirmed mosque dates.
- Enable nature and mosque photos separately. Check image credit, next photo, offline cache; if unavailable record Alathan/photo log messages (no private URLs).
- Existing settings and prayer cache must survive install -r. No production release or merge until actual device acceptance.


## Build 82 visual feedback — next build acceptance
- Build 82 manually signed with the unchanged test key and installed (versionCode=82). Device screenshot confirms five prayer cards and iqama are fully visible but clock seconds were detached in RTL, app identity repeated, date placement and weather details poor, and image fetch unavailable. Do not mark visual acceptance complete.
- Check the centered, single fixed-width time text including smaller seconds (RTL and LTR), date / Hijri grouping, one app name, optional device model, weather three-day forecast, readable gold/white card typography and finite-height prayer row. Check status and version options, and compare with Tizen's visual hierarchy.
- Turn on nature / mosque backgrounds: bundled original AI artwork appears immediately if no licensed cached photo is present. It must have a local-artwork credit, never pretend Wikimedia succeeded. Live network retries use verified Commons category plus search with the same license/host constraints. Test offline and online explicitly. Verify personal links are not replaced with the bundled artwork and disabled photos make no new photo requests. Record the source diagnostics from Settings (HTTP/DNS/TLS/timeout/rate-limit, etc.) before declaring live photos fixed.
- The mosque artwork is fictional, not the user's mosque; no prayer-source changes. Art files are about 4 MB combined. No production merge.


## Commons live-photo troubleshooting (after build 83)
- Device log showed repeated `Commons search yielded no eligible licensed landscape images` and `Photo unavailable: IllegalStateException`; this generic log is from the older path and does not establish a specific rejection reason. No direct live API response was available to the development environment.
- The first fetch tries a small exact-title set of public Commons file pages reviewed for landscape dimensions and CC BY-SA 4.0: `Mesmerizing Highland Landscape.jpg`, `Landscape Lake.jpg`, `Lake landscape picture.jpg`, `Sunset in Eminonu.jpg`, `Ilyasi mosque Abbottabad.jpg`, `Masjid e Nabawi Courtyard Umbrellas.jpg`, `Courtyard of the Selimiye Mosque 3154.jpg`. Source URLs are their Commons `File:` pages; the live API still must confirm metadata/credit/license before displaying any file. The title set is not a bundled collection of these photos. Discovery remains enabled for subsequent rotations.
- Capture `adb logcat -d -s Alathan/photo:I` after enabling Nature or Islamic photos and closing Settings. Expect `Commons nature/curated: pages=... eligible=...` and `Image ready: Commons/nature ...`; same for `islamic`. Rejections are counted by category (dimensions, mime, source-url, image-url, metadata, license-url, license-or-credit). No raw response or personal URL is logged. Check image credit confirms Commons and author/license, not just local AI-art status; offline should still display the bundled or cached frame.
- Tests cover both API response shapes, strict attribution, normalized known-host links, canonical namespace-derived file titles, bounded original fallback, and rejection counts. Do not mark live retrieval accepted before testing on the TV.


## Confirmed Wikimedia thumbnail host migration (2026-12-21)
- Moh's PowerShell raw responses contained ten valid landscape search results (object-shaped pages) and one exact-title result (array-shaped pages). Every `thumburl` used `https://thumb.wikimedia.org/`; originals remained on `upload.wikimedia.org`. The previous hardcoded host rejected those thumbnails. Wikimedia migration: https://phabricator.wikimedia.org/T435538 and https://phabricator.wikimedia.org/T434821.
- Share an exact allowlist of those two image hosts across selection, cache validation and HTTP redirects. Keep originals restricted to `upload.wikimedia.org`, Commons API restricted to `commons.wikimedia.org`, and all existing HTTPS/DNS/size/credit/license validation intact. No domain wildcard.
- Trimmed public metadata from both user-supplied responses is included as unit-test fixtures (only fields used by the policy, no shell transcript or private data). The regression expects all 11 candidates to pass, and deceptive or unrelated hosts to fail. This confirms candidate selection, not on-device download/display; actual TV tests are still required.


## Build 85 screenshot feedback / TV polish (2026-12-21)
- User screenshot confirms a real Commons mosque photo with CC BY 2.0 attribution is displayed and overall layout is improved. Test nature rotation and offline re-open separately; no blanket acceptance yet.
- Arabic UI brand and launcher label are now `مواقيت الأذان`; English/German stay Mawaqit Alathan, with test launcher suffix retained. Device model centered above optional green Online; saved-day warning retains a full-width red row and is not optional.
- Gregorian date: automatic (10-second alternation), long or numeric with weekday via Content settings. Numeric is DD.MM.YYYY and respects chosen digits; no effect on mosque date/Hijri or prayer calculation.
- Occasions follow prayer tiles in Automatic/Bottom placement (phone and TV); explicit Header option remains functional. Optional next-prayer countdown stays beside the clock rather than duplicating occasion counters. Check layout on 720p/1080p and with larger font scale.
- Weather: Today/Tomorrow/localized weekday based on returned weather-city timezone; discard expired daily forecast rows across midnight. Always show observed last update, including saved status. Explicit high/low arrow order, preserve Open-Meteo and GeoNames attribution. Tests cover city time vs device time, date format, RTL digits, midnight/DST, weather timezone.
- Image credit is anchored at the physical bottom-left with translucent small background, still tappable and full credits available in settings. Check long author names and TV overscan.
- User's Tizen and Android screenshots show differing iqama values (for example 12:46 vs 12:36 although Dhuhr time 12:31 matches). Treat this as a separate exact-mosque-source validation, not a visual fix. No prayer source, prayer/iqama computation, audio or signature changes. Preserve draft until physical device review.
