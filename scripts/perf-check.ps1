<#
 AutoFit app performance check (NFR evidence). Run with the emulator connected and the app installed:
   powershell -ExecutionPolicy Bypass -File scripts\perf-check.ps1                 # AutoFit_Fresh
   powershell -ExecutionPolicy Bypass -File scripts\perf-check.ps1 -Avd Pixel_8    # real data (History scroll)
 The emulator is found by AVD NAME, never by serial (serials follow start order). Pixel_8 is allowed here because
 this script only force-stops, launches, reads dumpsys output and swipes.

 Measures: cold start (10 runs), memory (dumpsys meminfo), History scroll smoothness (dumpsys gfxinfo), APK size.
 Writes docs/reports/perf-results.md.

 SAFE: it never uninstalls, never clears app data and never changes device settings. It only force-stops the app
 (a cold start needs that), launches it, reads dumpsys output and sends swipe input.

 NOTE: DEBUG builds are slower than release builds (no code shrinking, debuggable runtime), so these numbers are
 UPPER BOUNDS for what a release build would show.
#>
param([string]$Avd = 'AutoFit_Fresh')

$ErrorActionPreference = 'Continue'   # 'Stop' only after the device lookup (see lib\AutoFitDevice.ps1)
. (Join-Path $PSScriptRoot 'lib\AutoFitDevice.ps1')
$pkg = 'com.autofitmy'
$activity = 'com.autofitmy/com.autofit.MainActivity'   # applicationId com.autofitmy; the class stays in namespace com.autofit
$root = Split-Path -Parent $PSScriptRoot

$adb = Get-AdbPath
$env:ANDROID_SERIAL = Get-EmulatorByAvd $adb $Avd   # every plain `& $adb shell` below goes to this device only
Assert-Booted $adb $env:ANDROID_SERIAL $Avd
$ErrorActionPreference = 'Stop'
if (-not ((& $adb shell pm list packages $pkg) -match $pkg)) { throw "$pkg is not installed." }

$model = (& $adb shell getprop ro.product.model).Trim()
$api = (& $adb shell getprop ro.build.version.sdk).Trim()
$date = Get-Date -Format 'yyyy-MM-dd HH:mm'

# 1. Cold start
Write-Host 'Cold start: 10 runs...'
$times = @()
for ($i = 1; $i -le 10; $i++) {
    & $adb shell am force-stop $pkg | Out-Null
    Start-Sleep -Seconds 2
    $out = & $adb shell am start -W -n $activity
    $m = $out | Select-String 'TotalTime:\s*(\d+)'
    if ($m) { $times += [int]$m.Matches[0].Groups[1].Value }
    Start-Sleep -Seconds 2
}
if ($times.Count -eq 0) { throw 'Could not parse TotalTime.' }
$sorted = $times | Sort-Object
$median = if ($sorted.Count % 2) { $sorted[[int](($sorted.Count - 1) / 2)] } else { ($sorted[$sorted.Count / 2 - 1] + $sorted[$sorted.Count / 2]) / 2 }

# 2. Memory (after the last start and 5 s)
Start-Sleep -Seconds 5
$mem = & $adb shell dumpsys meminfo $pkg
$totalPss = ($mem | Select-String '^\s*TOTAL PSS:\s*(\d+)' | Select-Object -First 1)
$totalKb = if ($totalPss) { $totalPss.Matches[0].Groups[1].Value } else { ($mem | Select-String '^\s*TOTAL\s+(\d+)' | Select-Object -First 1).Matches[0].Groups[1].Value }
$java = ($mem | Select-String 'Java Heap:\s+(\d+)' | Select-Object -First 1).Matches[0].Groups[1].Value
$native = ($mem | Select-String 'Native Heap:\s+(\d+)' | Select-Object -First 1).Matches[0].Groups[1].Value

# 3. Scrolling smoothness on History
& $adb shell dumpsys gfxinfo $pkg reset | Out-Null
Read-Host 'Open History (with the imported data) and press Enter' | Out-Null
for ($i = 1; $i -le 10; $i++) {
    if ($i % 2) { & $adb shell input swipe 540 1700 540 500 250 } else { & $adb shell input swipe 540 500 540 1700 250 }
    Start-Sleep -Milliseconds 700
}
$gfx = & $adb shell dumpsys gfxinfo $pkg
function GfxVal($pattern) { $x = $gfx | Select-String $pattern | Select-Object -First 1; if ($x) { $x.Matches[0].Groups[1].Value } else { 'n/a' } }
$frames = GfxVal 'Total frames rendered:\s*(\d+)'
$janky = GfxVal 'Janky frames:\s*(\d+)'
$jankyPct = ($gfx | Select-String 'Janky frames:\s*\d+ \(([\d.]+)%\)' | Select-Object -First 1)
$jankyPct = if ($jankyPct) { $jankyPct.Matches[0].Groups[1].Value } else { 'n/a' }
$p50 = GfxVal '50th percentile:\s*(\d+)ms'
$p90 = GfxVal '90th percentile:\s*(\d+)ms'
$p99 = GfxVal '99th percentile:\s*(\d+)ms'

# 4. APK size
$apks = Get-ChildItem (Join-Path $root 'app\build\outputs\apk') -Recurse -Filter '*.apk' -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -notmatch 'androidTest' }
$apkLines = if ($apks) { ($apks | ForEach-Object { "- $($_.Directory.Name)/$($_.Name): {0:N2} MB" -f ($_.Length / 1MB) }) -join "`n" } else { '- no APK found (run assembleDebug first)' }

$dir = Join-Path $root 'docs\reports'
New-Item -ItemType Directory -Force $dir | Out-Null
@"
# Performance results

Device: $model (AVD $Avd), API $api. Date: $date. Debug build: slower than release, so these are upper bounds.

## Cold start (``am start -W`` TotalTime, 10 runs)
- min: $($sorted[0]) ms, median: $median ms, max: $($sorted[-1]) ms
- all runs: $($times -join ', ') ms

## Memory (5 s after the last start)
- TOTAL PSS: $totalKb KB
- Java heap: $java KB, Native heap: $native KB

## Scrolling, History (10 flings)
- Total frames: $frames, janky: $janky ($jankyPct %)
- Frame time percentiles: p50 $p50 ms, p90 $p90 ms, p99 $p99 ms

## APK size
$apkLines
"@ | Set-Content -Encoding utf8 (Join-Path $dir 'perf-results.md')
Write-Host "Wrote docs\reports\perf-results.md"
