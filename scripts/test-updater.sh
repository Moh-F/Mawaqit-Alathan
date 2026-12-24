#!/usr/bin/env bash
# Emulator test of the updater with a real update: version OLD is installed, a local server offers version NEW.
# usage: test-updater.sh silent|notice OLD.apk NEW.apk    (both debug builds with UPDATE_URL=http://10.0.2.2:8000/latest.json)
#   silent  Android 12+: nothing happens while the app is open, it updates itself after leaving it, the next start says what is new
#   notice  older Android: a small notice, the window opens on request, "Update" ends in the installer of Android; the update is a trial build
set -u
MODE=$1 OLD=$2 NEW=$3
PKG=com.mohdev.alathan
mkdir -p shots www
shot() { adb exec-out screencap -p > "shots/$MODE-$1.png"; }
ui() { adb exec-out uiautomator dump /dev/tty 2>/dev/null | tr -d '\r'; }
fail() { echo "FAIL: $*"; shot fail; ui | grep -o 'text="[^"]*"' | grep -v '""'; adb logcat -d | grep -E "Alathan/|AndroidRuntime|PackageInstaller" | tail -60; exit 1; }
# waits up to $2 seconds until the screen shows the text $1
# and keeps that screen in SCREEN: reading it takes seconds on old Android, and the notice goes away by itself
sees() { for _ in $(seq "$2"); do SCREEN=$(ui); grep -qF "$1" <<< "$SCREEN" && return 0; sleep 1; done; return 1; }
# presses the item with exactly the text $1 on that screen
press() {
  local b; b=$(grep -oE "text=\"$1\"[^>]*bounds=\"\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]\"" <<< "$SCREEN" | head -1 | grep -oE '[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+' | tr -c '0-9\n' ' ')
  [ -n "$b" ] || fail "no '$1' on the screen"
  read -r x1 y1 x2 y2 <<< "$b"; echo "press $1: $b"; adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
}
code() { adb shell dumpsys package $PKG | grep -oE "versionCode=[0-9]+" | head -1 | cut -d= -f2; }
open_app() { adb shell am start -W -n $PKG/.MainActivity > /dev/null; }
logged() { for _ in $(seq "$2"); do adb logcat -d | grep -qF "$1" && return 0; sleep 1; done; return 1; }

cp "$NEW" www/new.apk
jq -n --arg sha "$(sha256sum "$NEW" | cut -d' ' -f1)" --argjson size "$(stat -c %s "$NEW")" \
  --arg ar "$(cat release_notes/ar.md)" --arg en "$(cat release_notes/en.md)" --arg de "$(cat release_notes/de.md)" \
  '{version:"9.9.9",build:1001,minBuild:1,mandatory:false,notes:{ar:$ar,en:$en,de:$de},assets:{android:{url:"http://10.0.2.2:8000/new.apk",sha256:$sha,size:$size}}}' > www/latest.json
# notice: the release is not newer, only the trial for test devices is
if [ "$MODE" = notice ]; then
  jq '.trial=true' www/latest.json > www/trial.json
  jq '.build=1000' www/latest.json > www/stable.json && mv www/stable.json www/latest.json
fi
python3 -m http.server 8000 --directory www > server.log 2>&1 &
SERVER=$!
trap 'kill $SERVER' EXIT

# Android explains full-screen mode once per device in a window over the app; mark it as seen
adb shell settings put secure immersive_mode_confirmations confirmed
adb install -r -g "$OLD" || fail "install"
# a clock that changes every second keeps uiautomator from ever reading the screen
printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="showSeconds">false</string><string name="showCountdown">false</string></map>' > settings.xml
adb push settings.xml /data/local/tmp/settings.xml > /dev/null && adb shell chmod 644 /data/local/tmp/settings.xml
adb shell "run-as $PKG mkdir -p shared_prefs; run-as $PKG cp /data/local/tmp/settings.xml shared_prefs/settings.xml" || fail "settings"
# a fresh emulator has no network for a moment; the app looks for updates only once at its start
for _ in $(seq 60); do adb shell ping -c 1 -W 1 10.0.2.2 > /dev/null 2>&1 && break; sleep 1; done
adb logcat -c
if [ "$MODE" = silent ]; then
  adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow
  echo "== 1. open: downloads, but neither installs nor asks"
  open_app
  logged "downloaded in the background" 90 || fail "no background download"
  sleep 8
  [ "$(code)" = 1000 ] || fail "installed while the app was open"
  ui | grep -q "9\.9\.9" && fail "asked although it is silent"
  shot 1-open
  echo "== 2. left: updates itself"
  adb shell input keyevent KEYCODE_HOME
  for _ in $(seq 90); do [ "$(code)" = 1001 ] && break; sleep 1; done
  [ "$(code)" = 1001 ] || fail "not updated after leaving the app (version $(code))"
  echo "== 3. next start (Arabic): the notice, then the window"
  sleep 3
  adb shell cmd locale set-app-locales $PKG --locales ar
  open_app
  sees "تم التحديث" 30 || fail "no notice after the update"
  shot 2-notice
  press "شو الجديد"
  sees "تمام" 10 || fail "window did not open"
  grep -qF "التحديثات تُثبَّت وحدها" <<< "$SCREEN" || fail "changes not in the window"
  shot 3-window
  press "تمام"
  sleep 3   # the tap has to arrive and "seen" has to be saved before the process is killed
  adb shell am force-stop $PKG; open_app; sleep 10
  ui | grep -qF "تم التحديث" && fail "the notice came twice"
else
  echo "== 1. a notice, no window"
  open_app
  # old Android spends the first touch of a full-screen app on showing the system bars; let an empty spot take it
  sleep 3; adb shell input tap 5 5
  sees "Update available" 40 || fail "no notice"
  shot 1-notice
  grep -qF "Skip this version" <<< "$SCREEN" && fail "the window opened by itself"
  echo "== 2. the window on request"
  press "Show"; sleep 2; shot 1b-pressed
  sees "Skip this version" 10 || fail "window did not open"
  grep -qF "Trial version" <<< "$SCREEN" || fail "the trial is not marked as one"
  grep -qF "updates install by themselves" <<< "$SCREEN" || fail "changes not in the window"
  shot 2-window
  echo "== 3. Update ends at Android's own question"
  press "Update"
  for _ in $(seq 60); do F=$(adb shell dumpsys window windows | grep -E "mCurrentFocus"); echo "$F" | grep -qiE "packageinstaller|settings" && break; sleep 1; done
  echo "$F" | grep -qiE "packageinstaller|settings" || fail "no installer: $F"
  shot 3-installer
fi
adb logcat -d | grep -q "FATAL EXCEPTION" && fail "a crash in the log"
echo "PASSED: $MODE"
