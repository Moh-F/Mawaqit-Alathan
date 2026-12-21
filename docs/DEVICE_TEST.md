# Android dashboard device acceptance

Run the latest successful **PR #19 CI** workflow, then download the
`Mawaqit-Alathan-test-<run number>` artifact and extract its APK.

## Isolation and installation

- Test package: `com.mohdev.alathan.test`, version name `1.0.4-test`.
- Production package: `com.mohdev.alathan` (unchanged).
- The test instance has its own settings/cache. Enter the exact Mawaqit mosque-page URL
  manually; do not copy private preferences or uninstall the production app.
- Production update checks, production analytics, remote crash reports and remote
  developer controls are disabled in this build. Local diagnostics and the optional
  LAN settings panel remain available. Weather/photos remain opt-in.
- GitHub-hosted CI debug signing keys can differ between runs. For repeated in-place
  test updates, use a consistent trusted local debug keystore. If Android rejects an
  APK due to a signature or version mismatch, stop and investigate; do not uninstall
  either app automatically.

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
