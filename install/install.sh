#!/usr/bin/env bash
# Installs Jellyfin Ride on a Peloton connected over USB (or adb over Wi-Fi) and turns it on.
# Usage: ./install.sh [path/to/jellyfin-ride.apk]
# With more than one device connected, pick the Peloton: ANDROID_SERIAL=<serial> ./install.sh
set -euo pipefail

PACKAGE="app.jellyfinride"
SERVICE="$PACKAGE/$PACKAGE.RideService"
HERE="$(cd "$(dirname "$0")" && pwd)"
APK="${1:-$(ls "$HERE"/jellyfin-ride*.apk 2>/dev/null | head -n 1)}"

fail() { echo "Error: $*" >&2; exit 1; }

command -v adb >/dev/null || fail "adb not found. Install Android platform-tools: https://developer.android.com/tools/releases/platform-tools"
[ -n "$APK" ] && [ -f "$APK" ] || fail "APK not found. Put jellyfin-ride.apk next to this script or pass its path."

# "serial state" for each device adb sees, limited to ANDROID_SERIAL when that is set.
device_states() {
  adb devices | sed '1d' | awk -v only="${ANDROID_SERIAL:-}" 'NF >= 2 && (only == "" || $1 == only) { print $1, $2 }'
}

# adb's own wait-for-device hangs silently on an unapproved device, so poll and explain instead.
wait_for_peloton() {
  local said="" states ready message
  while true; do
    states="$(device_states)"
    ready="$(awk '$2 == "device" { print $1 }' <<<"$states")"
    case "$(grep -c . <<<"$ready" || true)" in
      1) export ANDROID_SERIAL="$ready"; return ;;
      0) ;;
      *) fail "More than one device is connected ($(echo $ready)). Pick the Peloton with: ANDROID_SERIAL=<serial> $0" ;;
    esac
    if grep -q unauthorized <<<"$states"; then
      message="Tap Allow on the \"Allow USB debugging?\" prompt on the Peloton's screen..."
    else
      message="Waiting for the Peloton. Plug it in and make sure USB debugging is on (Ctrl+C to stop)..."
    fi
    [ "$message" != "$said" ] && echo "$message"
    said="$message"
    sleep 2
  done
}

wait_for_peloton
adb shell pm path com.peloton.activity >/dev/null 2>&1 || fail "The connected device ($ANDROID_SERIAL) doesn't look like a Peloton."
sdk="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
[ "$sdk" -ge 29 ] || fail "This Peloton runs Android API $sdk; Jellyfin Ride needs Android 10 (API 29) or newer."

echo "Installing $(basename "$APK")..."
if ! output="$(adb install -r "$APK" 2>&1)"; then
  if grep -q INSTALL_FAILED_UPDATE_INCOMPATIBLE <<<"$output"; then
    fail "A copy of Jellyfin Ride signed with a different key is already installed (a release vs. a build of your own).
Remove it with \"adb uninstall $PACKAGE\" and run this again. That also clears its saved server and Jellyfin sign-in."
  fi
  fail "Install failed: $output"
fi

echo "Allowing it to see when the ride screen opens..."
adb shell appops set "$PACKAGE" GET_USAGE_STATS allow

echo "Turning on the accessibility service..."
current="$(adb shell settings get secure enabled_accessibility_services | tr -d '\r')"
others=""
if [ "$current" != "null" ] && [ -n "$current" ]; then
  others="$(tr ':' '\n' <<<"$current" | grep -v "^$SERVICE\$" | paste -sd ':' - || true)"
fi
# Removing and re-adding the service makes Android rebind it, so an update takes effect now.
adb shell settings put secure enabled_accessibility_services "${others:-null}" >/dev/null
sleep 1
adb shell settings put secure enabled_accessibility_services "${others:+$others:}$SERVICE"
adb shell settings put secure accessibility_enabled 1

enabled="$(adb shell settings get secure enabled_accessibility_services | tr -d '\r')"
[[ ":$enabled:" == *":$SERVICE:"* ]] || fail "The accessibility service didn't stay on. Try running this again."

echo
echo "Done. On the Peloton, open Entertainment and tap the Jellyfin tile,"
echo "then enter your Jellyfin server's address."
