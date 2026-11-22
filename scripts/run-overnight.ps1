<#
 Unattended night run of the spec queue. Start it yourself before bed (this is the owner's approval for the night):
   powershell -ExecutionPolicy Bypass -File scripts\run-overnight.ps1                 # until no ready spec, a STOP, or 06:30
   powershell -ExecutionPolicy Bypass -File scripts\run-overnight.ps1 -StopAt 05:00 -MaxSpecs 3
 Each spec runs in its own fresh headless Claude Code session ("/run-queue overnight": exactly one spec, stacked on the
 previous spec branch), so no single session grows huge. Each session is capped at -SpecMinutes (default 120). After the queue: full regression (zero tokens) and a phone
 notification. Nothing is merged or pushed; the guard hook still blocks commits on master and adb on other emulators.
 Before starting: laptop plugged in and not sleeping, AutoFit_Fresh running alone, Pixel_8 closed, ntfy topic set.
#>
param([string]$StopAt = '06:30', [int]$MaxSpecs = 6, [int]$MaxTurns = 400, [int]$SpecMinutes = 120, [switch]$SkipRegression)
$ErrorActionPreference = 'Continue'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$night = Get-Date -Format 'yyyy-MM-dd'
$logDir = Join-Path $root 'docs\reports\nightly'; New-Item -ItemType Directory -Force $logDir | Out-Null
$log = Join-Path $logDir "$night-run.log"
function Log($m) { $line = "$(Get-Date -Format 'HH:mm:ss') $m"; Add-Content -Path $log -Value $line; Write-Host $line }
function Notify($t, $m, $p = 'default') { & powershell -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'notify.ps1') -Title $t -Message $m -Priority $p | Out-Null }
$deadline = [datetime]::ParseExact($StopAt, 'HH:mm', $null)
if ($deadline -lt (Get-Date)) { $deadline = $deadline.AddDays(1) }

# Tools the night session may use without asking. Edits are auto-accepted; anything not listed is refused (the run then STOPs).
$allowed = @(
  'Read','Write','Edit','Glob','Grep','Task','Agent','TodoWrite','mcp__maestro','mcp__context7',
  'Bash(./gradlew.bat:*)','Bash(.\gradlew.bat:*)',
  'Bash(powershell -ExecutionPolicy Bypass -File scripts\preflight.ps1:*)','Bash(powershell -ExecutionPolicy Bypass -File scripts/preflight.ps1:*)',
  'Bash(powershell -ExecutionPolicy Bypass -File scripts\fresh-test.ps1:*)','Bash(powershell -ExecutionPolicy Bypass -File scripts/fresh-test.ps1:*)',
  'Bash(git rm --cached:*)','Bash(git restore --staged:*)',
  'Bash(powershell -ExecutionPolicy Bypass -File scripts\regression.ps1:*)','Bash(powershell -ExecutionPolicy Bypass -File scripts/regression.ps1:*)',
  'Bash(powershell -ExecutionPolicy Bypass -File scripts\notify.ps1:*)','Bash(powershell -ExecutionPolicy Bypass -File scripts/notify.ps1:*)',
  'Bash(git switch:*)','Bash(git add:*)','Bash(git commit:*)','Bash(git branch:*)','Bash(git status:*)','Bash(git diff:*)',
  'Bash(git log:*)','Bash(git show:*)','Bash(git rev-parse:*)','Bash(git merge-base:*)',
  'Bash(adb devices:*)','Bash(adb -s:*)',
  'Bash(maestro test:*)','Bash(maestro --device:*)','Bash(maestro.bat test:*)','Bash(maestro.bat --device:*)',
  'Bash(ls:*)','Bash(cat:*)','Bash(head:*)','Bash(tail:*)','Bash(grep:*)','Bash(find:*)','Bash(wc:*)','Bash(mkdir:*)','Bash(mv:*)'
) -join ','

Log "night start; stop at $($deadline.ToString('HH:mm')); max $MaxSpecs specs"
Notify 'AutoFit night run started' "Queue run until $($deadline.ToString('HH:mm'))" 'low'
$shipped = @(); $endReason = 'no ready spec left'
for ($i = 1; $i -le $MaxSpecs; $i++) {
    if ((Get-Date) -gt $deadline) { $endReason = "time limit $StopAt"; break }
    $pre = & powershell -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'preflight.ps1') -SkipBuild -AllowSpecBranch 2>&1 | Out-String
    if ($pre -notmatch 'PREFLIGHT: PASS') {
        $endReason = "preflight: $((($pre -split "`n") | Where-Object { $_ -match 'PREFLIGHT' }) -join ' ')"; break
    }
    $before = (Get-Content (Join-Path $root 'docs\reports\queue-log.md') -ErrorAction SilentlyContinue | Measure-Object -Line).Lines
    Log "spec run ${i}: claude -p /run-queue overnight"
    $json = Join-Path $logDir "$night-spec$i.json"
    # Run the session as a background job with a time cap, so a hung build, emulator or session cannot eat the whole night.
    $job = Start-Job -ScriptBlock {
        param($r, $a, $t, $j)
        Set-Location $r
        & claude -p "/run-queue overnight" --permission-mode acceptEdits --allowedTools $a --max-turns $t --output-format json 2>&1 | Out-File -FilePath $j -Encoding UTF8
    } -ArgumentList $root, $allowed, $MaxTurns, $json
    $capSec = [int][math]::Max(600, [math]::Min($SpecMinutes * 60, ($deadline.AddMinutes(30) - (Get-Date)).TotalSeconds))
    $timedOut = $false
    if (-not (Wait-Job $job -Timeout $capSec)) {
        $timedOut = $true
        Stop-Job $job -ErrorAction SilentlyContinue
        # Stop-Job ends the job host; also end the claude/node process it started (matched by the prompt text).
        Get-CimInstance Win32_Process -ErrorAction SilentlyContinue |
            Where-Object { $_.CommandLine -and $_.CommandLine -match 'run-queue overnight' } |
            ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
    }
    Remove-Job $job -Force -ErrorAction SilentlyContinue
    $new = Get-Content (Join-Path $root 'docs\reports\queue-log.md') -ErrorAction SilentlyContinue | Select-Object -Skip $before
    $last = ($new | Select-Object -Last 1)
    if ($timedOut) { $last = "TIMEOUT after $([int]($capSec/60)) min (hung build, emulator or session; tree may be dirty). Last log: $last" }
    elseif (-not $last) { $last = "no queue-log line: session crashed or hit the usage limit; see $json" }
    Log "spec run $i ended: $last"
    if (-not $timedOut -and $last -match 'SHIP') { $shipped += ($last -split '\|')[1].Trim(); Notify 'Ship card ready' $last; continue }
    if ($last -match 'NONE READY|no ready') { $endReason = 'no ready spec left'; break }
    $endReason = "STOP: $last"; Notify 'AutoFit night run STOPPED' "$last" 'high'; break
}
Log "queue ended: $endReason; shipped tonight: $($shipped -join ', ')"

if (-not $SkipRegression) {
    Log 'full regression (zero tokens)'
    $reg = & powershell -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'regression.ps1') -Full 2>&1 | Out-String
    $verdict = (($reg -split "`n") | Where-Object { $_ -match 'REGRESSION:' } | Select-Object -Last 1)
    Log "regression: $verdict"
}
$msg = "Shipped: $(if ($shipped) { $shipped -join ', ' } else { 'none' }). End: $endReason. $verdict"
Notify 'AutoFit night run finished' $msg $(if ($verdict -match 'FAIL' -or $endReason -match 'STOP') { 'high' } else { 'default' })
Log "night end: $msg"
