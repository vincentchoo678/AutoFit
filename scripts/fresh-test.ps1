<#
 AutoFit instrumented tests on AutoFit_Fresh ONLY (found by AVD name, never by serial).

 Usage (PowerShell, from the project root):
   powershell -ExecutionPolicy Bypass -File scripts\fresh-test.ps1                       # functional suite, perf excluded
   powershell -ExecutionPolicy Bypass -File scripts\fresh-test.ps1 -Class com.autofit.ui.PlateauFlowTest
   powershell -ExecutionPolicy Bypass -File scripts\fresh-test.ps1 -Perf                 # com.autofit.perf only
   powershell -ExecutionPolicy Bypass -File scripts\fresh-test.ps1 -NoBuild              # reuse the built APKs

 HARD RULES: never a Gradle connected* task (it uninstalls the app and wipes data), never uninstall, never pm clear,
 never Pixel_8. `am instrument` exits 0 even when tests fail, so the result is parsed from its output.
 Full output goes to docs\reports\test-runs\ (git-ignored).
#>
param([string]$Class = '', [switch]$Perf, [switch]$NoBuild)

$ErrorActionPreference = 'Continue'
. (Join-Path $PSScriptRoot 'lib\AutoFitDevice.ps1')
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

if ($Class -and $Perf) { Stop-AutoFit 'use -Class or -Perf, not both.' }

$adb = Get-AdbPath
$serial = Get-EmulatorByAvd $adb $TestAvd
Assert-NotRealData $adb $serial
Assert-Booted $adb $serial $TestAvd
Write-Host "Target: $TestAvd ($serial)" -ForegroundColor Cyan

$appApk = Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk'
$testApk = Join-Path $root 'app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk'

if (-not $NoBuild) {
    & (Join-Path $root 'gradlew.bat') assembleDebug assembleDebugAndroidTest
    if ($LASTEXITCODE -ne 0) { Stop-AutoFit "Gradle build failed (exit $LASTEXITCODE)." }
}
foreach ($apk in @($appApk, $testApk)) {
    if (-not (Test-Path $apk)) { Stop-AutoFit "APK missing: $apk (run without -NoBuild)." }
    $r = (& $adb -s $serial install -r $apk 2>&1 | Out-String)
    if ($r -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE') {
        Stop-AutoFit "a differently signed build (the release from release-smoke) is on $TestAvd. Uninstall it there only: adb -s $serial uninstall com.autofitmy"
    }
    if ($r -notmatch 'Success') { Write-Host $r; Stop-AutoFit "install failed: $(Split-Path -Leaf $apk)" }
    Write-Host "Installed $(Split-Path -Leaf $apk)"
}

if ($Class) {
    $filter = @('-e', 'class', $Class)
    $label = (($Class -split '\.')[-1]) -replace '#', '-'
} elseif ($Perf) {
    $filter = @('-e', 'package', 'com.autofit.perf')
    $label = 'perf'
} else {
    # Perf timings are kept out of the functional run so host load cannot fail a migration check.
    $filter = @('-e', 'notPackage', 'com.autofit.perf')
    $label = 'full'
}

$runDir = Join-Path $root 'docs\reports\test-runs'
New-Item -ItemType Directory -Force $runDir | Out-Null
$log = Join-Path $runDir ('{0}-{1}.txt' -f (Get-Date -Format 'yyyy-MM-dd_HHmm'), $label)

Write-Host "Running: am instrument -w $($filter -join ' ')" -ForegroundColor Cyan
$out = @(& $adb -s $serial shell am instrument -w @filter 'com.autofitmy.test/androidx.test.runner.AndroidJUnitRunner' 2>&1 |
    ForEach-Object { $line = "$_"; Write-Host $line; $line })
$header = @(
    '# AutoFit instrumented run',
    "# avd: $TestAvd ($serial)  filter: $($filter -join ' ')  date: $(Get-Date -Format 'yyyy-MM-dd HH:mm')",
    ''
)
($header + $out) | Out-File -FilePath $log -Encoding utf8

$text = $out -join "`n"
$failed = @($out | ForEach-Object { if ($_ -match '^\d+\) (\S+)\((\S+)\)') { "$($Matches[2])#$($Matches[1])" } })

Write-Host ''
Write-Host "Log: $log"
if ($text -match 'OK \((\d+) tests?\)') {
    $n = [int]$Matches[1]
    if ($n -eq 0) { Write-Host 'FAIL: 0 tests ran (check the class name).' -ForegroundColor Red; exit 1 }
    Write-Host "PASS: $n tests" -ForegroundColor Green
    exit 0
}
if ($text -match 'Tests run: (\d+),\s+Failures: (\d+)') {
    Write-Host "FAIL: $($Matches[2]) of $($Matches[1])" -ForegroundColor Red
    $failed | ForEach-Object { Write-Host "  - $_" -ForegroundColor Red }
    exit 1
}
if ($text -match 'INSTRUMENTATION_FAILED|Process crashed|INSTRUMENTATION_RESULT: shortMsg') {
    Write-Host 'FAIL: instrumentation crashed or failed to start (see the log).' -ForegroundColor Red
    exit 1
}
Write-Host 'FAIL: no result line in the output (see the log).' -ForegroundColor Red
exit 1
