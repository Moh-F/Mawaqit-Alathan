#!/usr/bin/env bash
# Settings backup on an emulator: save, uninstall the app, install it again, restore. Needs assembleDebug assembleDebugAndroidTest.
set -euo pipefail
APK=$(ls app/build/outputs/apk/debug/*.apk | head -1); TEST=$(ls app/build/outputs/apk/androidTest/debug/*.apk | head -1)
PKG=com.mohdev.alathan
SDK=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
put() {
  adb install -r -t "$APK" > /dev/null; adb install -r -t "$TEST" > /dev/null
  if [ "$SDK" -lt 29 ]; then adb shell pm grant $PKG android.permission.WRITE_EXTERNAL_STORAGE; adb shell pm grant $PKG android.permission.READ_EXTERNAL_STORAGE || true; fi
}
step() {
  adb shell am instrument -w -e class "$PKG.BackupDeviceTest#$1" $PKG.test/androidx.test.runner.AndroidJUnitRunner | tee "step-$1.txt"
  grep -q '^OK (1 test)' "step-$1.txt"
}
adb shell rm -rf /sdcard/Download/MohApps
put; step before
adb uninstall $PKG.test > /dev/null; adb uninstall $PKG > /dev/null
echo "after uninstalling:"; adb shell ls -l /sdcard/Download/MohApps
[ "$(adb shell ls /sdcard/Download/MohApps | grep -c '\.json')" = 7 ]
put; step after
step pictures || true
adb pull /sdcard/backup-1.png . || true; adb pull /sdcard/backup-2.png . || true
