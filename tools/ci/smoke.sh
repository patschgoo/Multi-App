#!/usr/bin/env bash
# Emulator smoke test (picked 10A): installs the APK, starts Multi-App, opens every area once and fails on a
# crash or "App reagiert nicht" (ANR). Runs inside reactivecircus/android-emulator-runner.
set -u
apk="$1"; pkg=com.multiapp
adb wait-for-device
adb shell settings put global window_animation_scale 0 || true
adb shell settings put global transition_animation_scale 0 || true
adb shell settings put global animator_duration_scale 0 || true
adb install -r -g "$apk" || { echo "::error::Install failed"; exit 1; }
adb logcat -c
adb shell am start -W -n $pkg/.MainActivity || true
sleep 8
mods="KALENDER AUFGABEN NOTIZEN DATEIEN RECHNER UHR ARCHIVE APPS WERKZEUGE TRESOR GALERIE BIBLIOTHEK MUSIK EINSTELLUNGEN"
fail=0
for m in $mods; do
  adb shell am start -n $pkg/.MainActivity -f 0x34000000 --es open "$m" >/dev/null 2>&1
  sleep 4
  if ! adb shell pidof $pkg >/dev/null; then echo "::error::Multi-App is not running after opening $m"; fail=1; fi
  echo "opened $m"
done
adb shell input keyevent KEYCODE_BACK; sleep 2
adb logcat -d > smoke-logcat.txt || true
if grep -n -A25 "FATAL EXCEPTION" smoke-logcat.txt | grep -q "$pkg"; then
  grep -n -A25 "FATAL EXCEPTION" smoke-logcat.txt | head -60 | while IFS= read -r l; do echo "::error::$l"; done; fail=1
fi
if grep -q "ANR in $pkg" smoke-logcat.txt; then
  grep -n -A10 "ANR in $pkg" smoke-logcat.txt | head -20 | while IFS= read -r l; do echo "::error::$l"; done; fail=1
fi
[ $fail = 0 ] && echo "Smoke test OK: all areas opened without a crash"
exit $fail
