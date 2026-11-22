<#
 Zero-token regression gate (no AI involved). Runs only on AutoFit_Fresh (found by AVD name).
   powershell -ExecutionPolicy Bypass -File scripts\regression.ps1 -Quick   # build + unit tests + Maestro flows tagged smoke (all flows if none tagged)
   powershell -ExecutionPolicy Bypass -File scripts\regression.ps1 -Full    # + every androidTest (fresh-test) + every Maestro flow + monkey (last)
 Reports: docs\reports\test-runs\ (JUnit/HTML, git-ignored); -Full also writes docs\reports\nightly\<date>.md.
 Ends with "REGRESSION: PASS" or "REGRESSION: FAIL (<parts>)" and the matching exit code.
#>
param([switch]$Quick, [switch]$Full, [switch]$NoMonkey)
if (-not $Quick -and -not $Full) { $Quick = $true }
$ErrorActionPreference = 'Continue'
. (Join-Path $PSScriptRoot 'lib\AutoFitDevice.ps1')
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$stamp = Get-Date -Format 'yyyy-MM-dd_HHmm'
$runDir = Join-Path $root 'docs\reports\test-runs'
New-Item -ItemType Directory -Force $runDir | Out-Null
$results = [ordered]@{}
$fails = @()

# Device: exactly one emulator and it is AutoFit_Fresh.
$adb = Get-AdbPath
$running = Get-RunningEmulators $adb
if ($running.Count -ne 1 -or $running[0].Avd -ne $TestAvd) {
    Write-Host "REGRESSION: FAIL (device: need exactly one emulator, $TestAvd)" -ForegroundColor Red; exit 1
}
$serial = $running[0].Serial

# 1. Build + unit tests
$out = & (Join-Path $root 'gradlew.bat') assembleDebug testDebugUnitTest --quiet 2>&1 | Out-String
$xml = Get-ChildItem (Join-Path $root 'app\build\test-results\testDebugUnitTest') -Filter *.xml -ErrorAction SilentlyContinue
$tests = 0; $failed = 0
foreach ($f in $xml) { [xml]$x = Get-Content $f.FullName; $tests += [int]$x.testsuite.tests; $failed += [int]$x.testsuite.failures + [int]$x.testsuite.errors }
if ($LASTEXITCODE -ne 0 -or $failed -gt 0) { $fails += 'unit'; $results['Unit tests'] = "FAIL ($failed of $tests)"; ($out -split "`n" | Select-Object -Last 20) | Write-Host }
else { $results['Unit tests'] = "PASS ($tests)" }

# 2. androidTests (Full only), through the guarded script
if ($Full) {
    $ft = & powershell -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'fresh-test.ps1') 2>&1 | Out-String
    $line = ($ft -split "`n" | Where-Object { $_ -match '^(PASS|FAIL):' } | Select-Object -Last 1)
    if ($LASTEXITCODE -ne 0) { $fails += 'androidTest'; $results['androidTests'] = "FAIL $line" } else { $results['androidTests'] = "$line".Trim() }
}

# 3. Maestro (CLI, no AI)
$maestro = Join-Path $env:USERPROFILE '.maestro\maestro\bin\maestro.bat'
if (-not (Test-Path $maestro)) { $maestro = 'maestro' }
$flowsDir = Join-Path $root 'maestro'
$tagArgs = @()
if ($Quick) {
    $smoke = Get-ChildItem $flowsDir -Filter *.yaml -ErrorAction SilentlyContinue | Where-Object { (Get-Content $_.FullName -Raw) -match '(?m)^\s*-\s*smoke\s*$' }
    if ($smoke) { $tagArgs = @('--include-tags=smoke') }
}
$junit = Join-Path $runDir "maestro-$stamp.xml"
& $maestro --device $serial test $flowsDir @tagArgs --format junit --output $junit 2>&1 | Tee-Object -Variable mo | Out-Null
$mok = ($LASTEXITCODE -eq 0)
if ($Full) { & $maestro --device $serial test $flowsDir --format html-detailed --output (Join-Path $runDir "maestro-$stamp.html") 2>&1 | Out-Null }
$mflows = 0; $mfail = 0
if (Test-Path $junit) { [xml]$j = Get-Content $junit; foreach ($s in $j.SelectNodes('//testsuite')) { $mflows += [int]$s.tests; $mfail += [int]$s.failures + [int]$s.errors } }
if (-not $mok -or $mfail -gt 0) { $fails += 'maestro'; $results['Maestro'] = "FAIL ($mfail of $mflows flows; $junit)" } else { $results['Maestro'] = "PASS ($mflows flows)" }

# 4. Monkey (Full only, LAST: random taps can delete test data). Airplane mode on so no AI call can start.
if ($Full -and -not $NoMonkey) {
    & $adb -s $serial shell cmd connectivity airplane-mode enable 2>&1 | Out-Null
    $mk = & powershell -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'monkey-check.ps1') 2>&1 | Out-String
    & $adb -s $serial shell cmd connectivity airplane-mode disable 2>&1 | Out-Null
    $r = ($mk -split "`n" | Where-Object { $_ -match '^RESULT:' } | Select-Object -Last 1)
    if ($r -match 'CRASH|ANR') { $fails += 'monkey' }
    $results['Monkey'] = "$r".Trim()
}

$summary = ($results.GetEnumerator() | ForEach-Object { "- $($_.Key): $($_.Value)" }) -join "`n"
Write-Host $summary
if ($Full) {
    $nightDir = Join-Path $root 'docs\reports\nightly'; New-Item -ItemType Directory -Force $nightDir | Out-Null
    $head = "# Nightly regression $stamp`n`nCommit: $((git rev-parse --short HEAD).Trim()) on $((git branch --show-current).Trim())`n`n"
    Set-Content -Path (Join-Path $nightDir "$stamp.md") -Value ($head + $summary + "`n`nReports: docs/reports/test-runs/*-$stamp.*`n") -Encoding UTF8
}
if ($fails.Count) { Write-Host ("REGRESSION: FAIL (" + ($fails -join ', ') + ")") -ForegroundColor Red; exit 1 }
Write-Host 'REGRESSION: PASS' -ForegroundColor Green; exit 0
