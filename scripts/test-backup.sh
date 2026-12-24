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
# Android 10 scans the whole storage right after booting. A file saved during that scan is indexed by the scan as well and
# then cannot be removed by the app: one old backup too many stays, nothing is lost. Not what is tested here.
if [ "$SDK" = 29 ]; then
  for _ in $(seq 60); do adb logcat -d | grep -q 'MediaProvider: End Intent.*MEDIA_MOUNTED dat=file:///storage/emulated' && break; sleep 2; done
fi
adb shell rm -rf /sdcard/Download/MohApps
put; step before
adb uninstall $PKG.test > /dev/null; adb uninstall $PKG > /dev/null
echo "after uninstalling:"; adb shell ls -l /sdcard/Download/MohApps
[ "$(adb shell ls /sdcard/Download/MohApps | grep -c '\.json')" = 7 ]
put; step after
step pictures || true
adb pull /sdcard/backup-1.png . || true; adb pull /sdcard/backup-2.png . || true
