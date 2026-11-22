<#
 One-time setup of the agent tools approved on 22 Nov 2026 (execution plan T1-T4).
 Run from the project root in a NORMAL PowerShell window (not as admin):
   powershell -ExecutionPolicy Bypass -File scripts\setup-agent-tools.ps1

 What it does (each step is skipped if already done):
   1. Android CLI (Google) via winget                       -> T3
   2. JAVA_HOME = Android Studio's bundled JBR, if not set   -> needed by Maestro
   3. Maestro CLI into %USERPROFILE%\.maestro + user PATH     -> T4
   4. Firebase CLI login (browser opens; use the AutoFit Gmail) -> T2
 Context7 and Maestro MCP are configured in .mcp.json, the Firebase plugin in .claude\settings.json (both in the repo).
 This script never touches an emulator, never runs Gradle, never reads local.properties.
#>
$ErrorActionPreference = 'Continue'
function Ok($m)   { Write-Host "  OK   $m" -ForegroundColor Green }
function Warn($m) { Write-Host "  !!   $m" -ForegroundColor Yellow }
function Step($m) { Write-Host "`n== $m" -ForegroundColor Cyan }

Step 'Prerequisites'
if (Get-Command node -ErrorAction SilentlyContinue) { Ok "node $(node --version) (needed for npx MCP servers)" }
else { Warn 'Node.js not found. Install it (winget install -e --id OpenJS.NodeJS.LTS), then re-run this script.' }

Step '1. Android CLI'
if (Get-Command android -ErrorAction SilentlyContinue) { Ok 'Android CLI already installed' }
else {
    winget install -e --id Google.AndroidCLI --accept-source-agreements --accept-package-agreements
    if ($LASTEXITCODE -eq 0) { Ok 'Android CLI installed (open a NEW terminal to use the android command)' } else { Warn "winget exit $LASTEXITCODE" }
}

Step '2. JAVA_HOME'
$javaHome = [Environment]::GetEnvironmentVariable('JAVA_HOME', 'User')
if (-not $javaHome) { $javaHome = $env:JAVA_HOME }
if ($javaHome -and (Test-Path (Join-Path $javaHome 'bin\java.exe'))) { Ok "JAVA_HOME = $javaHome" }
else {
    $candidates = @(
        "$env:ProgramFiles\Android\Android Studio\jbr",
        "$env:LOCALAPPDATA\Programs\Android Studio\jbr"
    ) + (Get-ChildItem "$env:LOCALAPPDATA\Programs" -Directory -Filter 'Android Studio*' -ErrorAction SilentlyContinue | ForEach-Object { Join-Path $_.FullName 'jbr' })
    $jbr = $candidates | Where-Object { Test-Path (Join-Path $_ 'bin\java.exe') } | Select-Object -First 1
    if ($jbr) {
        [Environment]::SetEnvironmentVariable('JAVA_HOME', $jbr, 'User'); $env:JAVA_HOME = $jbr
        Ok "JAVA_HOME set to Android Studio's JBR: $jbr"
    } else { Warn 'Android Studio JBR not found. Install JDK 17+ (winget install -e --id EclipseAdoptium.Temurin.17.JDK) and re-run.' }
}
if ($env:JAVA_HOME) { & (Join-Path $env:JAVA_HOME 'bin\java.exe') -version 2>&1 | Select-Object -First 1 | ForEach-Object { Ok $_ } }

Step '3. Maestro CLI'
$maestroRoot = Join-Path $env:USERPROFILE '.maestro'
$maestroBat = Get-ChildItem $maestroRoot -Recurse -Filter 'maestro.bat' -ErrorAction SilentlyContinue | Select-Object -First 1
if (-not $maestroBat) {
    $zip = Join-Path $env:TEMP 'maestro.zip'
    try {
        Invoke-WebRequest 'https://github.com/mobile-dev-inc/maestro/releases/latest/download/maestro.zip' -OutFile $zip -UseBasicParsing
        New-Item -ItemType Directory -Force $maestroRoot | Out-Null
        Expand-Archive $zip -DestinationPath $maestroRoot -Force
        $maestroBat = Get-ChildItem $maestroRoot -Recurse -Filter 'maestro.bat' | Select-Object -First 1
    } catch { Warn "Maestro download failed: $($_.Exception.Message)" }
}
if ($maestroBat) {
    $bin = $maestroBat.DirectoryName
    $userPath = [Environment]::GetEnvironmentVariable('Path', 'User')
    if (($userPath -split ';') -notcontains $bin) {
        [Environment]::SetEnvironmentVariable('Path', ($userPath.TrimEnd(';') + ';' + $bin), 'User')
        Ok "Added to user PATH: $bin"
    }
    $env:Path += ";$bin"
    Ok "Maestro: $(& $maestroBat.FullName --version 2>&1 | Select-Object -Last 1)"
}

Step '4. Firebase login (browser opens; sign in with the AutoFit Gmail)'
if (Get-Command npx -ErrorAction SilentlyContinue) {
    npx -y firebase-tools@latest login
    npx -y firebase-tools@latest projects:list
} else { Warn 'npx not found, skipped (install Node.js first).' }

Step 'Done'
Write-Host '  Close this window and Android Studio''s terminal, open a new one, then start Claude Code in the project.'
Write-Host '  Claude Code will ask once to approve the project MCP servers (context7, maestro) and the Firebase plugin: approve them.'
Write-Host '  Then ask Claude Code:  "Run /mcp and check context7, maestro and firebase are connected, then install the Android skills for AGP 9, edge-to-edge and R8 with the android skills command."'
