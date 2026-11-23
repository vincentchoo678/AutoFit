<#
 Stage 0 of the spec pipeline (/ship-spec). Read-only checks, changes nothing.
   powershell -ExecutionPolicy Bypass -File scripts\preflight.ps1                # full: git + baseline build/tests + device
   powershell -ExecutionPolicy Bypass -File scripts\preflight.ps1 -SkipBuild     # git + device only
   powershell -ExecutionPolicy Bypass -File scripts\preflight.ps1 -NoDevice      # specs with no UI change
   powershell -ExecutionPolicy Bypass -File scripts\preflight.ps1 -AllowSpecBranch # overnight: may start from the previous spec branch
 Prints one line per check and ends with PREFLIGHT: PASS or PREFLIGHT: FAIL (<reason>).
#>
param([switch]$SkipBuild, [switch]$NoDevice, [switch]$AllowSpecBranch)
$ErrorActionPreference = 'Continue'
. (Join-Path $PSScriptRoot 'lib\AutoFitDevice.ps1')
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$fail = @()

# 1. Git: on master, nothing modified or staged (untracked scratch folders are allowed).
$branch = (git rev-parse --abbrev-ref HEAD).Trim()
# The queue and its log are updated on master between specs (shipped/blocked rows); they ride along on the next spec branch.
$dirty = git status --porcelain | Where-Object { $_ -notmatch '^\?\? ' -and $_ -notmatch 'docs/spec-queue\.md|docs/reports/queue-log\.md|\.idea/|docs/reports/autopilot/' }
if ($branch -eq 'master') { Write-Host 'OK   git: on master' }
elseif ($AllowSpecBranch -and $branch -like 'spec/*') { Write-Host "OK   git: on $branch (stacked night)" }
else { $fail += "not on master (on $branch)" }
if ($dirty) { $fail += 'uncommitted changes: ' + (($dirty | ForEach-Object { $_.Substring(3) }) -join ', ') } else { Write-Host 'OK   git: working tree clean' }

# 2. Baseline build + unit tests (so a later failure is ours, not inherited).
if (-not $SkipBuild) {
    $out = & (Join-Path $root 'gradlew.bat') assembleDebug testDebugUnitTest --quiet 2>&1 | Out-String
    if ($LASTEXITCODE -ne 0) { $fail += 'baseline build/unit tests fail'; ($out -split "`n" | Select-Object -Last 25) | Write-Host }
    else { Write-Host 'OK   baseline: assembleDebug + testDebugUnitTest green' }
}

# 3. Device: exactly one emulator, and it is AutoFit_Fresh (never the real-data AVD).
if (-not $NoDevice) {
    $adb = Get-AdbPath
    $running = Get-RunningEmulators $adb
    $desc = ($running | ForEach-Object { "$($_.Serial)=$($_.Avd)" }) -join ', '
    if ($running.Count -ne 1) { $fail += "expected exactly 1 running emulator ($TestAvd), found $($running.Count): $desc" }
    elseif ($running[0].Avd -ne $TestAvd) { $fail += "the running emulator is '$($running[0].Avd)', not $TestAvd" }
    else { Write-Host "OK   device: $TestAvd ($($running[0].Serial)) is the only emulator" }
}

if ($fail.Count) { Write-Host ('PREFLIGHT: FAIL (' + ($fail -join '; ') + ')') -ForegroundColor Red; exit 1 }
Write-Host 'PREFLIGHT: PASS' -ForegroundColor Green
