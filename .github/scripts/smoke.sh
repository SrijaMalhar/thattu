#!/usr/bin/env bash
# Runs the screen smoke test on the connected emulator.
# Installs the debug app and its test APK with runtime permissions granted, runs the test,
# then pulls back each screen's screenshot and visible text plus the device log.
# Exits non-zero if the test fails or the app crashes.
set -u

PKG=com.srijamalhar.thattu
OUT=smoke-out
mkdir -p "$OUT"

adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk

# Suppress system crash/ANR dialogs so a slow launcher under the software renderer cannot pop
# an "isn't responding" dialog over the app mid-test, and zero out animations that race
# UiAutomator into stale nodes. These are the two causes of this job's historic flake.
adb shell settings put global hide_error_dialogs 1
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0

adb logcat -c

adb shell am instrument -w "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tee "$OUT/instrument.txt"

adb exec-out run-as "$PKG" tar -cf - files/smoke > "$OUT/smoke.tar" \
  && tar -xf "$OUT/smoke.tar" -C "$OUT" \
  && rm "$OUT/smoke.tar"
adb logcat -d > "$OUT/logcat.txt"

# One notice per screen with the text it showed, so the result is readable from the run page.
if [ -f "$OUT/files/smoke/summary.txt" ]; then
  while IFS= read -r line; do
    msg="${line#*: }"
    msg="${msg//%/%25}"
    echo "::notice title=${line%%:*}::${msg}"
  done < "$OUT/files/smoke/summary.txt"
fi

join() { sed ':a;N;$!ba;s/%/%25/g;s/\n/%0A/g'; }

if grep -q "^OK (" "$OUT/instrument.txt" && ! grep -q "FAILURES!!!\|Process crashed" "$OUT/instrument.txt"; then
  echo "Smoke test passed."
  exit 0
fi

failure=$(sed -n '/There w[a-z]* [0-9]* failure/,/^FAILURES/p' "$OUT/instrument.txt" | head -20 | join)
crash=$(grep -A 20 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -25 | join)
[ -n "$failure" ] && echo "::error title=Smoke test failed::${failure}"
[ -n "$crash" ] && echo "::error title=App crash::${crash}"
[ -z "$failure$crash" ] && echo "::error title=Smoke test failed::$(tail -15 "$OUT/instrument.txt" | join)"
exit 1
