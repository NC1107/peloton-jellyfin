# Installs Jellyfin Ride on a Peloton connected over USB (or adb over Wi-Fi) and turns it on.
# Usage: powershell -ExecutionPolicy Bypass -File install.ps1 [path\to\jellyfin-ride.apk]
# With more than one device connected, pick the Peloton: $env:ANDROID_SERIAL = "<serial>" first.
param([string]$Apk)
# Continue, not Stop: Windows PowerShell 5.1 turns any adb stderr output into a fatal error under Stop.
$ErrorActionPreference = "Continue"

$Package = "app.jellyfinride"
$Service = "$Package/$Package.RideService"

function Fail($message) {
    Write-Host "Error: $message" -ForegroundColor Red
    exit 1
}

if (-not $Apk) {
    $Apk = Get-ChildItem $PSScriptRoot -Filter "jellyfin-ride*.apk" | Select-Object -First 1 -ExpandProperty FullName
}
if (-not $Apk -or -not (Test-Path $Apk)) { Fail "APK not found. Put jellyfin-ride.apk next to this script or pass its path." }

# Most people installing this have never needed adb, so fetch Google's copy rather than send them off to find it.
function DownloadPlatformTools {
    Write-Host "adb not found, downloading Android platform-tools from Google..."
    $zip = Join-Path $PSScriptRoot "platform-tools.zip"
    # Windows PowerShell 5.1 defaults to TLS versions Google no longer accepts.
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    $ProgressPreference = "SilentlyContinue"
    try {
        Invoke-WebRequest "https://dl.google.com/android/repository/platform-tools-latest-windows.zip" -OutFile $zip -UseBasicParsing -ErrorAction Stop
        Expand-Archive $zip -DestinationPath $PSScriptRoot -Force -ErrorAction Stop
    } catch {
        Fail "Couldn't download platform-tools. Check the internet connection and run this again."
    } finally {
        Remove-Item $zip -ErrorAction SilentlyContinue
    }
}

$AdbPath = (Get-Command adb -ErrorAction SilentlyContinue).Source
if (-not $AdbPath) {
    $AdbPath = Join-Path $PSScriptRoot "platform-tools\adb.exe"
    if (-not (Test-Path $AdbPath)) { DownloadPlatformTools }
}
function Adb { & $AdbPath @args }

# "serial state" pairs for each device adb sees, limited to ANDROID_SERIAL when that is set.
function DeviceStates {
    Adb devices | Select-Object -Skip 1 | ForEach-Object {
        $parts = -split $_
        if ($parts.Count -ge 2 -and (-not $env:ANDROID_SERIAL -or $parts[0] -eq $env:ANDROID_SERIAL)) {
            [pscustomobject]@{ Serial = $parts[0]; State = $parts[1] }
        }
    }
}

# adb's own wait-for-device hangs silently on an unapproved device, so poll and explain instead.
$said = ""
while ($true) {
    $states = @(DeviceStates)
    $ready = @($states | Where-Object State -eq "device")
    if ($ready.Count -gt 1) {
        Fail "More than one device is connected ($($ready.Serial -join ', ')). Pick the Peloton with: `$env:ANDROID_SERIAL = `"<serial>`""
    }
    if ($ready.Count -eq 1) {
        $env:ANDROID_SERIAL = $ready[0].Serial
        break
    }
    if ($states | Where-Object State -eq "unauthorized") {
        $message = "Tap Allow on the `"Allow USB debugging?`" prompt on the Peloton's screen..."
    } else {
        $message = "Waiting for the Peloton. Plug it in and make sure USB debugging is on (Ctrl+C to stop)..."
    }
    if ($message -ne $said) { Write-Host $message }
    $said = $message
    Start-Sleep -Seconds 2
}

Adb shell pm path com.peloton.activity *> $null
if ($LASTEXITCODE -ne 0) { Fail "The connected device ($env:ANDROID_SERIAL) doesn't look like a Peloton." }
$sdk = [int]"$(Adb shell getprop ro.build.version.sdk)".Trim()
if ($sdk -lt 29) { Fail "This Peloton runs Android API $sdk; Jellyfin Ride needs Android 10 (API 29) or newer." }

Write-Host "Installing $(Split-Path $Apk -Leaf)..."
$output = "$(Adb install -r $Apk 2>&1)"
if ($LASTEXITCODE -ne 0) {
    if ($output -match "INSTALL_FAILED_UPDATE_INCOMPATIBLE") {
        Fail ("A copy of Jellyfin Ride signed with a different key is already installed (a release vs. a build of your own).`n" +
              "Remove it with `"adb uninstall $Package`" and run this again. That also clears its saved server and Jellyfin sign-in.")
    }
    Fail "Install failed: $output"
}

Write-Host "Allowing it to see when the ride screen opens..."
Adb shell appops set $Package GET_USAGE_STATS allow

Write-Host "Turning on the accessibility service..."
$current = "$(Adb shell settings get secure enabled_accessibility_services)".Trim()
$others = @()
if ($current -and $current -ne "null") { $others = @($current.Split(":") | Where-Object { $_ -and $_ -ne $Service }) }
# Removing and re-adding the service makes Android rebind it, so an update takes effect now.
$without = if ($others.Count -gt 0) { $others -join ":" } else { "null" }
Adb shell settings put secure enabled_accessibility_services $without | Out-Null
Start-Sleep -Seconds 1
Adb shell settings put secure enabled_accessibility_services (($others + $Service) -join ":")
Adb shell settings put secure accessibility_enabled 1

$enabled = "$(Adb shell settings get secure enabled_accessibility_services)".Trim()
if (-not ($enabled.Split(":") -contains $Service)) { Fail "The accessibility service didn't stay on. Try running this again." }

Write-Host ""
Write-Host "Done. On the Peloton, open Entertainment and tap the Jellyfin tile,"
Write-Host "then enter your Jellyfin server's address."
