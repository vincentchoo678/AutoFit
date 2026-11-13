<#
 AutoFit random UI stress test (robustness evidence).

 !!! RUN IT ONLY ON A THROWAWAY EMULATOR WITH AIRPLANE MODE ON !!!
 Random taps can delete workouts, routines and folders, and with a network they could start BILLED AI calls
 (Generate routine, exercise swaps). Never point this at the main emulator (emulator-5554) or a real phone.

 Usage (PowerShell, from the project root):
   $env:ANDROID_SERIAL = "emulator-5556"
   powershell -ExecutionPolicy Bypass -File scripts\monkey-check.ps1            # random seed
   powershell -ExecutionPolicy Bypass -File scripts\monkey-check.ps1 -Seed 42   # fixed seed (repeatable)

 Writes docs/reports/monkey-<seed>.txt and prints whether a crash or ANR was found.
#>
param([long]$Seed = (Get-Random -Minimum 1 -Maximum 1000000))

$ErrorActionPreference = 'Stop'
$pkg = 'com.autofit'
$protected = 'emulator-5554'   # the owner's main emulator with real data
$root = Split-Path -Parent $PSScriptRoot

# Safety gate: an explicit target is required, and it must not be the main emulator.
if ([string]::IsNullOrWhiteSpace($env:ANDROID_SERIAL)) {
    throw "Refusing to run: set `$env:ANDROID_SERIAL to a THROWAWAY emulator first (for example emulator-5556)."
}
if ($env:ANDROID_SERIAL -eq $protected) {
    throw "Refusing to run: $protected is the main emulator. Use a throwaway emulator with airplane mode on."
}

$adb = (Get-Command adb -ErrorAction SilentlyContinue).Source
if (-not $adb) { $adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe' }
if (-not (Test-Path $adb)) { throw 'adb not found (add it to PATH or install the Android SDK platform-tools).' }
# adb honours ANDROID_SERIAL, so every call below goes to that device only.
$state = (& $adb get-state 2>$null)
if ($state -ne 'device') { throw "Device $($env:ANDROID_SERIAL) is not connected." }
if (-not ((& $adb shell pm list packages $pkg) -match $pkg)) { throw "$pkg is not installed on $($env:ANDROID_SERIAL)." }

$airplane = (& $adb shell settings get global airplane_mode_on).Trim()
if ($airplane -ne '1') { Write-Warning 'Airplane mode looks OFF on this device. Turn it on to avoid billed AI calls.' }

$outFile = Join-Path $root "docs\reports\monkey-$Seed.txt"
Write-Host "Running monkey on $($env:ANDROID_SERIAL), seed $Seed, 5000 events..."
$output = & $adb shell monkey -p $pkg --throttle 150 --pct-syskeys 0 -s $Seed -v 5000 2>&1
$header = @(
    "# AutoFit monkey run",
    "# device: $($env:ANDROID_SERIAL)  seed: $Seed  date: $(Get-Date -Format 'yyyy-MM-dd HH:mm')  airplane_mode_on: $airplane",
    "# command: adb shell monkey -p $pkg --throttle 150 --pct-syskeys 0 -s $Seed -v 5000",
    ""
)
($header + $output) | Out-File -FilePath $outFile -Encoding utf8

$text = $output -join "`n"
$crash = $text -match '// CRASH:'
$anr = ($text -match 'ANR in') -or ($text -match '// NOT RESPONDING')
$finished = $text -match 'Monkey finished'

Write-Host "Saved: $outFile"
if ($crash) { Write-Host 'RESULT: CRASH found (see the "// CRASH:" block in the file).' -ForegroundColor Red }
if ($anr) { Write-Host 'RESULT: ANR found (see "ANR in" / "NOT RESPONDING" in the file).' -ForegroundColor Red }
if (-not $crash -and -not $anr) {
    if ($finished) { Write-Host 'RESULT: no crash, no ANR (Monkey finished).' -ForegroundColor Green }
    else { Write-Host 'RESULT: no crash or ANR marker, but "Monkey finished" is missing: check the file.' -ForegroundColor Yellow }
}
