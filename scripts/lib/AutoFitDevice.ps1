<#
 Shared device helpers for the AutoFit scripts. Dot-source it from a script in scripts\:
   . (Join-Path $PSScriptRoot 'lib\AutoFitDevice.ps1')

 Devices are ALWAYS identified by AVD name, never by serial number: serials follow emulator START ORDER, so
 emulator-5554 is not always the real-data emulator (lesson of 18 Nov 2026).

 Callers should run with $ErrorActionPreference = 'Continue' while using these helpers: adb writes to stderr, and
 Windows PowerShell 5.1 turns redirected native stderr into terminating errors under 'Stop'.
#>

$RealDataAvd = 'Pixel_8'        # 462 real workouts: look only, except backed-up installs (scripts\backup-real.ps1)
$TestAvd = 'AutoFit_Fresh'      # all testing

function Stop-AutoFit([string]$Message) {
    Write-Host "STOP: $Message" -ForegroundColor Red
    exit 1
}

function Get-AdbPath {
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $p = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
    if (Test-Path $p) { return $p }
    Stop-AutoFit 'adb not found (add platform-tools to PATH or install the Android SDK platform-tools).'
}

# AVD name of one serial, or $null. `emu avd name` prints the name, then "OK".
function Get-AvdName([string]$Adb, [string]$Serial) {
    $first = & $Adb -s $Serial emu avd name 2>$null | Select-Object -First 1
    if ($first) { return "$first".Trim() }
    return $null
}

# Every running emulator as @{ Serial; Avd }.
function Get-RunningEmulators([string]$Adb) {
    $list = @()
    foreach ($line in (& $Adb devices 2>$null)) {
        if ("$line" -match '^(emulator-\d+)\s+device\s*$') {
            $serial = $Matches[1]
            $name = Get-AvdName $Adb $serial
            if (-not $name) { $name = '(unknown)' }
            $list += [pscustomobject]@{ Serial = $serial; Avd = $name }
        }
    }
    return ,$list
}

# Serial of the emulator whose AVD name is exactly $Name; otherwise STOP and say what IS running.
function Get-EmulatorByAvd([string]$Adb, [string]$Name) {
    $running = Get-RunningEmulators $Adb
    $hit = $running | Where-Object { $_.Avd -ceq $Name } | Select-Object -First 1
    if ($hit) { return $hit.Serial }
    if ($running.Count -eq 0) { $names = 'none' }
    else { $names = ($running | ForEach-Object { "$($_.Avd) ($($_.Serial))" }) -join ', ' }
    Stop-AutoFit "$Name is not running. Running emulators: $names. Start $Name from Device Manager (one emulator at a time on 16 GB)."
}

function Assert-Booted([string]$Adb, [string]$Serial, [string]$Name) {
    $deadline = (Get-Date).AddSeconds(120)
    while ($true) {
        $v = (& $Adb -s $Serial shell getprop sys.boot_completed 2>$null | Out-String).Trim()
        if ($v -eq '1') { return }
        if ((Get-Date) -gt $deadline) { Stop-AutoFit "emulator $Name not fully booted after 120 s: Cold Boot Now in Device Manager." }
        Write-Host "Waiting for $Name to finish booting..."
        Start-Sleep -Seconds 3
    }
}

# Defence in depth: every script that installs, instruments or sends input calls this, even after a by-name lookup.
function Assert-NotRealData([string]$Adb, [string]$Serial) {
    $name = Get-AvdName $Adb $Serial
    if (-not $name) { Stop-AutoFit "could not read the AVD name of $Serial; refusing (it might be $RealDataAvd)." }
    if ($name -eq $RealDataAvd) { Stop-AutoFit "$Serial is $RealDataAvd (real data). This script never touches it." }
}
