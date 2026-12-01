#!/usr/bin/env bash
set -euo pipefail
mkdir -p artifacts/device
adb logcat -c
set +e
bash ./gradlew --no-daemon connectedDebugAndroidTest
result=$?
set -e
adb logcat -d -v threadtime > artifacts/device/logcat.txt || true
adb pull /sdcard/Android/data/io.github.quickrecorder.debug/files/screenshots artifacts/device/ || true
exit "$result"
