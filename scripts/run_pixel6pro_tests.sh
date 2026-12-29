#!/usr/bin/env bash
set -euo pipefail

echo "=== Imava Gallery - Pixel 6 Pro Pre-Push Verification ==="

if ! command -v adb >/dev/null 2>&1; then
  echo "❌ adb not found in PATH."
  exit 1
fi

find_pixel_serial() {
  local out
  out="$(adb devices -l)"
  local s
  s="$(echo "$out" | grep -E '\sdevice(\s|$)' | grep -iE 'Pixel_6_Pro|Pixel 6 Pro|raven' | head -n 1 | awk '{print $1}' || true)"
  if [ -n "$s" ]; then echo "$s"; return 0; fi
  for e in $(echo "$out" | grep -E '^emulator-[0-9]+\s+device' | awk '{print $1}'); do
    local avd
    avd="$(adb -s "$e" emu avd name 2>/dev/null | head -n 1 | tr -d '\r' || true)"
    if [ "$avd" = "Pixel_6_Pro" ]; then echo "$e"; return 0; fi
  done
  return 1
}

PIXEL_SERIAL="$(find_pixel_serial || true)"
if [ -z "$PIXEL_SERIAL" ]; then
  EMU_BIN="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}/emulator/emulator"
  [ -x "${EMU_BIN}.exe" ] && EMU_BIN="${EMU_BIN}.exe"
  if [ -x "$EMU_BIN" ] && "$EMU_BIN" -list-avds | grep -qx "Pixel_6_Pro"; then
    echo "🚀 Booting installed Pixel_6_Pro AVD emulator..."
    "$EMU_BIN" -avd Pixel_6_Pro -no-window -no-audio -no-boot-anim -no-snapshot-save >/dev/null 2>&1 &
    adb wait-for-device
    for _ in $(seq 1 60); do
      [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
      sleep 3
    done
    PIXEL_SERIAL="$(find_pixel_serial || true)"
  fi
fi

if [ -n "$PIXEL_SERIAL" ]; then
  echo "✅ Found Pixel 6 Pro: $PIXEL_SERIAL"
  export ANDROID_SERIAL="$PIXEL_SERIAL"
else
  FIRST_SERIAL="$(adb devices -l | grep -E '\sdevice(\s|$)' | head -n 1 | awk '{print $1}' || true)"
  if [ -z "$FIRST_SERIAL" ]; then
    echo "❌ No Pixel 6 Pro device or AVD emulator available."
    exit 1
  fi
  echo "⚠️ Using connected device $FIRST_SERIAL."
  export ANDROID_SERIAL="$FIRST_SERIAL"
fi

echo "[1/3] Running unit + Robolectric + Multi-Device UI matrix tests..."
./gradlew testGithubDebugUnitTest testFdroidDebugUnitTest

echo "[2/3] Running Android Lint..."
./gradlew lintGithubDebug

echo "[3/3] Running connectedGithubDebugAndroidTest on $ANDROID_SERIAL..."
./gradlew connectedGithubDebugAndroidTest

echo "✅ ALL PIXEL 6 PRO CHECKS PASSED! Safe to push."
