<#
.SYNOPSIS
Runs full Imava Gallery verification (unit/Robolectric + lint + connected Android tests)
against your Pixel 6 Pro (physical raven OR installed Pixel_6_Pro AVD emulator) before pushing to GitHub.
#>
param(
    [switch]$SkipUnitTests,
    [switch]$SkipLint
)

$ErrorActionPreference = "Stop"

Write-Host "=== Imava Gallery - Pixel 6 Pro Pre-Push Verification ===" -ForegroundColor Cyan

if (-not (Get-Command adb -ErrorAction SilentlyContinue)) {
    Write-Error "adb not found in PATH. Install Android Platform Tools or add adb to PATH."
    exit 1
}

function Find-TargetDevice {
    $raw = adb devices -l
    $lines = $raw | Where-Object { $_ -match "\sdevice(\s|$)" }
    $pixel = $lines | Where-Object { $_ -match "Pixel_6_Pro|Pixel 6 Pro|raven" } | Select-Object -First 1
    if ($pixel) { return ($pixel -split "\s+")[0] }
    $emu = $lines | Where-Object { $_ -match "^emulator-\d+" } | Select-Object -First 1
    if ($emu) {
        $s = ($emu -split "\s+")[0]
        $avd = (adb -s $s emu avd name 2>$null | Select-Object -First 1).Trim()
        if ($avd -eq "Pixel_6_Pro") { return $s }
    }
    return $null
}

$targetSerial = Find-TargetDevice
if (-not $targetSerial) {
    $emuExe = @(
        "$env:ANDROID_HOME\emulator\emulator.exe",
        "$env:ANDROID_SDK_ROOT\emulator\emulator.exe",
        "$env:LOCALAPPDATA\Android\Sdk\emulator\emulator.exe"
    ) | Where-Object { $_ -and (Test-Path $_) } | Select-Object -First 1

    if ($emuExe -and (& $emuExe -list-avds | Where-Object { $_ -eq "Pixel_6_Pro" })) {
        Write-Host "Launching installed Pixel_6_Pro AVD emulator..." -ForegroundColor Yellow
        Start-Process -FilePath $emuExe -ArgumentList "-avd Pixel_6_Pro -no-window -no-audio -no-boot-anim -no-snapshot-save" -WindowStyle Hidden
        adb wait-for-device
        $deadline = (Get-Date).AddMinutes(3)
        while ((Get-Date) -lt $deadline) {
            $boot = (adb shell getprop sys.boot_completed 2>$null).Trim()
            if ($boot -eq "1") { break }
            Start-Sleep -Seconds 3
        }
        $targetSerial = Find-TargetDevice
    }
}

if (-not $targetSerial) {
    $anyLine = (adb devices -l) | Where-Object { $_ -match "\sdevice(\s|$)" } | Select-Object -First 1
    if ($anyLine) {
        $targetSerial = ($anyLine -split "\s+")[0]
        Write-Warning "Using connected device $targetSerial (Pixel_6_Pro not found)."
    } else {
        Write-Error "No Pixel 6 Pro device or AVD emulator available. Connect phone or create Pixel_6_Pro AVD."
        exit 1
    }
}

$env:ANDROID_SERIAL = $targetSerial
Write-Host "Target device: $targetSerial" -ForegroundColor Green

if (-not $SkipUnitTests) {
    Write-Host "`n[1/3] Running unit + Robolectric + Multi-Device UI matrix tests..." -ForegroundColor Cyan
    .\gradlew.bat testGithubDebugUnitTest testFdroidDebugUnitTest
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

if (-not $SkipLint) {
    Write-Host "`n[2/3] Running Android Lint..." -ForegroundColor Cyan
    .\gradlew.bat lintGithubDebug
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

Write-Host "`n[3/3] Running connectedGithubDebugAndroidTest on $env:ANDROID_SERIAL..." -ForegroundColor Cyan
.\gradlew.bat connectedGithubDebugAndroidTest
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "`nALL PIXEL 6 PRO CHECKS PASSED! Safe to push to GitHub." -ForegroundColor Green
