#!/bin/bash
# Run only on the dedicated, disposable CameraDiary AVD.
set -eu
: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK}"
serial=${ANDROID_SERIAL:-emulator-5584}
adb="$ANDROID_HOME/platform-tools/adb"
d() { "$adb" -s "$serial" "$@"; }
avd=$(d emu avd name | tr -d '\r' | head -1)
[ "$avd" = CameraDiaryQA ] || { echo "Expected CameraDiaryQA AVD" >&2; exit 1; }
out=$1
mkdir -p "$out"
d shell cmd connectivity airplane-mode enable
d shell svc wifi disable
d shell svc data disable
snapshot() {
  package=$1
  apk=$2
  d install -r "$apk" >/dev/null
  entry=$(d shell cmd package resolve-activity --brief "$package" | tr -d '\r' | tail -1)
  d shell am start -W -n "$entry" > "$out/$package-start.txt"
  d shell uiautomator dump /sdcard/window.xml >/dev/null
  d pull /sdcard/window.xml "$out/$package.xml" >/dev/null
  python3 "$(dirname "$0")/classify-surface.py" "$out/$package.xml" "$package" > "$out/$package-surface.json"
  d shell dumpsys activity activities > "$out/$package-activities.txt"
  d exec-out screencap -p > "$out/$package.png"
  d shell am force-stop "$package"
}
snapshot local.cameradiary "$2"
snapshot com.weixikeji.privatecameraV2 "$3"
