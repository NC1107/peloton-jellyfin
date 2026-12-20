#!/usr/bin/env bash
# Installs Jellyfin Ride on a Peloton connected over USB (or adb over Wi-Fi) and turns it on.
# Usage: ./install.sh [path/to/jellyfin-ride.apk]
set -euo pipefail

PACKAGE="app.jellyfinride"
SERVICE="$PACKAGE/$PACKAGE.RideService"
HERE="$(cd "$(dirname "$0")" && pwd)"
APK="${1:-$(ls "$HERE"/jellyfin-ride*.apk 2>/dev/null | head -n 1)}"

fail() { echo "Error: $*" >&2; exit 1; }

command -v adb >/dev/null || fail "adb not found. Install Android platform-tools: https://developer.android.com/tools/releases/platform-tools"
[ -n "$APK" ] && [ -f "$APK" ] || fail "APK not found. Put jellyfin-ride.apk next to this script or pass its path."

echo "Waiting for the Peloton (allow USB debugging on its screen if asked)..."
adb wait-for-device
adb shell pm path com.peloton.activity >/dev/null 2>&1 || fail "The connected device doesn't look like a Peloton."
sdk="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
[ "$sdk" -ge 29 ] || fail "This Peloton runs Android API $sdk; Jellyfin Ride needs Android 10 (API 29) or newer."

echo "Installing $(basename "$APK")..."
adb install -r "$APK" >/dev/null

echo "Allowing it to see when the ride screen opens..."
adb shell appops set "$PACKAGE" GET_USAGE_STATS allow

echo "Turning on the accessibility service..."
current="$(adb shell settings get secure enabled_accessibility_services | tr -d '\r')"
others=""
if [ "$current" != "null" ] && [ -n "$current" ]; then
  others="$(printf '%s' "$current" | tr ':' '\n' | grep -v "^$SERVICE\$" | paste -sd ':' - || true)"
fi
# Removing and re-adding the service makes Android rebind it, so an update takes effect now.
adb shell settings put secure enabled_accessibility_services "${others:-null}" >/dev/null
sleep 1
adb shell settings put secure enabled_accessibility_services "${others:+$others:}$SERVICE"
adb shell settings put secure accessibility_enabled 1

echo
echo "Done. On the Peloton, open Entertainment and tap the Jellyfin tile,"
echo "then enter your Jellyfin server's address."
