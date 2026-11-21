<#
 Back up the REAL-DATA emulator's AutoFit database (Pixel_8, found by AVD name). The ONLY script allowed to target Pixel_8.

 Usage (PowerShell, from the project root):
   powershell -ExecutionPolicy Bypass -File scripts\backup-real.ps1                     # backup only
   powershell -ExecutionPolicy Bypass -File scripts\backup-real.ps1 -InstallDebugApk    # verified backup, then install -r the debug APK

 Writes docs\private\backup-<stamp>\ (git-ignored). The copy is made ON the device (the redirect sits inside the quoted
 shell command), so PowerShell never touches the binary bytes. Sizes are compared device vs local before success.
 Never uninstall, never pm clear, never the androidTest APK, never am instrument, never input events on Pixel_8.
#>
param([switch]$InstallDebugApk)

$ErrorActionPreference = 'Continue'
. (Join-Path $PSScriptRoot 'lib\AutoFitDevice.ps1')
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$pkg = 'com.autofit'

$adb = Get-AdbPath
$serial = Get-EmulatorByAvd $adb $RealDataAvd
Assert-Booted $adb $serial $RealDataAvd
Write-Host "Target: $RealDataAvd ($serial), backup" -ForegroundColor Cyan

$listing = (& $adb -s $serial shell run-as $pkg ls databases 2>&1 | Out-String)
if ($listing -notmatch '(?m)^autofit\.db\s*$') { Write-Host $listing; Stop-AutoFit "autofit.db not found in $pkg databases on $RealDataAvd." }

# Stop the app so nothing writes to the database or its WAL while the three files are copied.
& $adb -s $serial shell am force-stop $pkg | Out-Null

$stamp = Get-Date -Format 'yyyy-MM-dd_HHmm'
$dest = Join-Path $root "docs\private\backup-$stamp"
New-Item -ItemType Directory -Force $dest | Out-Null
$lines = @()
foreach ($suffix in @('db', 'db-wal', 'db-shm')) {
    $file = "autofit.$suffix"
    if ($listing -notmatch "(?m)^$([regex]::Escape($file))\s*$") { Write-Host "($file not present, skipped)"; continue }
    $tmp = "/sdcard/Download/autofit-$stamp.$suffix"
    & $adb -s $serial shell "run-as $pkg cat databases/$file > $tmp"
    $remoteSize = (& $adb -s $serial shell stat -c %s $tmp 2>&1 | Out-String).Trim()
    $local = Join-Path $dest $file
    & $adb -s $serial pull $tmp $local 2>&1 | Out-Null
    & $adb -s $serial shell rm -f $tmp | Out-Null
    $localSize = -1
    if (Test-Path $local) { $localSize = (Get-Item $local).Length }
    if ($remoteSize -notmatch '^\d+$' -or [long]$remoteSize -ne $localSize) {
        Stop-AutoFit "$file size mismatch (device '$remoteSize', local $localSize). Backup NOT verified; nothing installed."
    }
    if ($suffix -eq 'db' -and $localSize -le 0) { Stop-AutoFit 'autofit.db is 0 bytes. Backup NOT verified; nothing installed.' }
    $lines += ('{0}: {1:N0} bytes' -f $file, $localSize)
}

Write-Host "Backup verified: $dest" -ForegroundColor Green
$lines | ForEach-Object { Write-Host "  $_" -ForegroundColor Green }

if ($InstallDebugApk) {
    $apk = Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk'
    if (-not (Test-Path $apk)) { Stop-AutoFit "debug APK missing: $apk (build it first with .\gradlew.bat assembleDebug)." }
    $r = (& $adb -s $serial install -r $apk 2>&1 | Out-String)
    if ($r -notmatch 'Success') { Write-Host $r; Stop-AutoFit 'install -r failed on Pixel_8 (the backup above is intact).' }
    Write-Host 'Installed app-debug.apk on Pixel_8.' -ForegroundColor Green
    Write-Host 'Open History: expect 462+ workouts. If not, STOP and bring this output to the design chat.' -ForegroundColor Yellow
}
