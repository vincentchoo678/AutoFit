<#
 Release build smoke test on AutoFit_Fresh (found by AVD name). Pixel_8 is never touched.

 Usage (PowerShell, from the project root):
   powershell -ExecutionPolicy Bypass -File scripts\release-smoke.ps1
   powershell -ExecutionPolicy Bypass -File scripts\release-smoke.ps1 -ReplaceDebugOnFresh

 Debug and release share applicationId com.autofitmy, so a signed release cannot install over a debug install
 (INSTALL_FAILED_UPDATE_INCOMPATIBLE). Only with -ReplaceDebugOnFresh does the script uninstall the app, and only on
 AutoFit_Fresh. Writes docs\reports\release-smoke-<stamp>.md and .png. Never prints signing passwords.
#>
param([switch]$ReplaceDebugOnFresh)

$ErrorActionPreference = 'Continue'
. (Join-Path $PSScriptRoot 'lib\AutoFitDevice.ps1')
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$pkg = 'com.autofitmy'

# 1. Build and check the signature
& (Join-Path $root 'gradlew.bat') assembleRelease
if ($LASTEXITCODE -ne 0) { Stop-AutoFit "assembleRelease failed (exit $LASTEXITCODE)." }
$relDir = Join-Path $root 'app\build\outputs\apk\release'
$apk = Get-ChildItem $relDir -Filter '*.apk' -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $apk) { Stop-AutoFit "no release APK in $relDir." }
if ($apk.Name -match 'unsigned') { Stop-AutoFit 'release APK is unsigned: add signing values (README, "Signing a release build").' }

$btRoot = Join-Path $env:LOCALAPPDATA 'Android\Sdk\build-tools'
$apksigner = $null
$dirs = Get-ChildItem $btRoot -Directory -ErrorAction SilentlyContinue |
    Sort-Object { try { [version]$_.Name } catch { [version]'0.0' } } -Descending
foreach ($d in $dirs) { $p = Join-Path $d.FullName 'apksigner.bat'; if (Test-Path $p) { $apksigner = $p; break } }
if (-not $apksigner) { Stop-AutoFit "apksigner.bat not found under $btRoot." }
$verify = (& $apksigner verify --print-certs $apk.FullName 2>&1 | Out-String)
if ($LASTEXITCODE -ne 0) { Write-Host $verify; Stop-AutoFit 'apksigner verify failed.' }
$cert = ($verify -split "`r?`n" | Where-Object { $_ -match 'certificate SHA-256 digest' } | Select-Object -First 1)
if (-not $cert) { $cert = '(SHA-256 line not found)' }
Write-Host "Signed: $($apk.Name)  $cert" -ForegroundColor Green

# 2. Install on AutoFit_Fresh
$adb = Get-AdbPath
$serial = Get-EmulatorByAvd $adb $TestAvd
Assert-NotRealData $adb $serial
Assert-Booted $adb $serial $TestAvd
$r = (& $adb -s $serial install -r $apk.FullName 2>&1 | Out-String)
if ($r -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE') {
    if (-not $ReplaceDebugOnFresh) {
        Write-Host 'AutoFit_Fresh has the debug build. Re-run with -ReplaceDebugOnFresh to uninstall it there (AutoFit_Fresh test data only; Pixel_8 is never touched).' -ForegroundColor Yellow
        exit 1
    }
    Assert-NotRealData $adb $serial
    & $adb -s $serial uninstall $pkg | Out-Null
    $r = (& $adb -s $serial install $apk.FullName 2>&1 | Out-String)
}
if ($r -notmatch 'Success') { Write-Host $r; Stop-AutoFit 'release install failed.' }
Write-Host "Installed release on $TestAvd ($serial)" -ForegroundColor Cyan

# 3. Launch and check
& $adb -s $serial logcat -b all -c | Out-Null
$start = (& $adb -s $serial shell am start -W -n 'com.autofitmy/com.autofit.MainActivity' 2>&1 | Out-String)
$total = 'n/a'
if ($start -match 'TotalTime:\s*(\d+)') { $total = $Matches[1] }
Start-Sleep -Seconds 8
$appPid = (& $adb -s $serial shell pidof $pkg 2>&1 | Out-String).Trim()
$crashText = (& $adb -s $serial logcat -b crash -d 2>&1 | Out-String)
# Bluetooth lines in the crash buffer are an emulator quirk, not AutoFit.
$crashLines = @($crashText -split "`r?`n" | Where-Object { $_ -match 'com\.autofit' -and $_ -notmatch '(?i)bluetooth' })

$stamp = Get-Date -Format 'yyyy-MM-dd_HHmm'
$repDir = Join-Path $root 'docs\reports'
New-Item -ItemType Directory -Force $repDir | Out-Null
# Screenshot saved on the device then pulled: piping exec-out through PowerShell 5.1 would corrupt the PNG.
$png = Join-Path $repDir "release-smoke-$stamp.png"
& $adb -s $serial shell screencap -p "/sdcard/Download/release-smoke-$stamp.png" | Out-Null
& $adb -s $serial pull "/sdcard/Download/release-smoke-$stamp.png" $png 2>&1 | Out-Null
& $adb -s $serial shell rm -f "/sdcard/Download/release-smoke-$stamp.png" | Out-Null

$api = (& $adb -s $serial shell getprop ro.build.version.sdk 2>&1 | Out-String).Trim()
$pidOk = [bool]($appPid -match '^\d+')
$crashOk = ($crashLines.Count -eq 0)
$startOk = ($total -ne 'n/a')
function Mark([bool]$ok) { if ($ok) { 'PASS' } else { 'FAIL' } }
$overall = Mark ($pidOk -and $crashOk -and $startOk)

$crashBlock = '(none)'
if (-not $crashOk) { $crashBlock = ($crashLines | Select-Object -First 20) -join "`n" }
@"
# Release smoke test

Date: $(Get-Date -Format 'yyyy-MM-dd HH:mm'). AVD: $TestAvd, API $api. Overall: **$overall**

- APK: $($apk.Name), $('{0:N2}' -f ($apk.Length / 1MB)) MB
- Signature: $($cert.Trim())
- Cold start TotalTime: $total ms ($(Mark $startOk))
- Process alive 8 s after launch: $(Mark $pidOk) (pid '$appPid')
- No com.autofitmy line in logcat -b crash: $(Mark $crashOk)
- Screenshot: release-smoke-$stamp.png

Crash lines:
``````
$crashBlock
``````
"@ | Set-Content -Encoding utf8 (Join-Path $repDir "release-smoke-$stamp.md")

if ($overall -eq 'PASS') { Write-Host "RELEASE SMOKE: PASS (start $total ms)" -ForegroundColor Green }
else { Write-Host 'RELEASE SMOKE: FAIL (see the report)' -ForegroundColor Red }
Write-Host "Report: docs\reports\release-smoke-$stamp.md"
Write-Host 'Reminder: AutoFit_Fresh now has the RELEASE build. fresh-test.ps1 needs the debug build back (debug-signed); if its install fails, uninstall com.autofitmy on AutoFit_Fresh only.' -ForegroundColor Yellow
if ($overall -ne 'PASS') { exit 1 }
