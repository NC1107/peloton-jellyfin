# Installs Jellyfin Ride on a Peloton connected over USB (or adb over Wi-Fi) and turns it on.
# Usage: powershell -ExecutionPolicy Bypass -File install.ps1 [path\to\jellyfin-ride.apk]
param([string]$Apk)
$ErrorActionPreference = "Stop"

$Package = "app.jellyfinride"
$Service = "$Package/$Package.RideService"

function Fail($message) { Write-Host "Error: $message" -ForegroundColor Red; exit 1 }

if (-not (Get-Command adb -ErrorAction SilentlyContinue)) {
    $local = Join-Path $PSScriptRoot "platform-tools\adb.exe"
    if (Test-Path $local) { Set-Alias adb $local } else {
        Fail "adb not found. Install Android platform-tools: https://developer.android.com/tools/releases/platform-tools"
    }
}
if (-not $Apk) { $Apk = Get-ChildItem $PSScriptRoot -Filter "jellyfin-ride*.apk" | Select-Object -First 1 -ExpandProperty FullName }
if (-not $Apk -or -not (Test-Path $Apk)) { Fail "APK not found. Put jellyfin-ride.apk next to this script or pass its path." }

Write-Host "Waiting for the Peloton (allow USB debugging on its screen if asked)..."
adb wait-for-device
adb shell pm path com.peloton.activity *> $null
if ($LASTEXITCODE -ne 0) { Fail "The connected device doesn't look like a Peloton." }
$sdk = [int](adb shell getprop ro.build.version.sdk).Trim()
if ($sdk -lt 29) { Fail "This Peloton runs Android API $sdk; Jellyfin Ride needs Android 10 (API 29) or newer." }

Write-Host "Installing $(Split-Path $Apk -Leaf)..."
adb install -r $Apk | Out-Null
if ($LASTEXITCODE -ne 0) { Fail "Install failed." }

Write-Host "Allowing it to see when the ride screen opens..."
adb shell appops set $Package GET_USAGE_STATS allow

Write-Host "Turning on the accessibility service..."
$current = (adb shell settings get secure enabled_accessibility_services).Trim()
$others = @()
if ($current -and $current -ne "null") { $others = $current.Split(":") | Where-Object { $_ -and $_ -ne $Service } }
# Removing and re-adding the service makes Android rebind it, so an update takes effect now.
$without = if ($others.Count -gt 0) { $others -join ":" } else { "null" }
adb shell settings put secure enabled_accessibility_services $without | Out-Null
Start-Sleep -Seconds 1
adb shell settings put secure enabled_accessibility_services (($others + $Service) -join ":")
adb shell settings put secure accessibility_enabled 1

Write-Host ""
Write-Host "Done. On the Peloton, open Entertainment and tap the Jellyfin tile,"
Write-Host "then enter your Jellyfin server's address."
