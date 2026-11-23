<#
 Send a file (for example the autopilot final report) to the phone through ntfy as an attachment. Silent if the topic isn't set.
 Usage: powershell -ExecutionPolicy Bypass -File scripts\notify-file.ps1 -Path docs\reports\autopilot\2026-11-23-final.md [-Title "Autopilot report"]
 ntfy.sh keeps attachments for a few hours only; the file itself stays in the repo.
#>
param([Parameter(Mandatory)][string]$Path, [string]$Title = 'AutoFit report')
$topic = [Environment]::GetEnvironmentVariable('AUTOFIT_NTFY_TOPIC', 'User')
if (-not $topic) { $topic = $env:AUTOFIT_NTFY_TOPIC }
if (-not $topic) { Write-Host "notify-file: AUTOFIT_NTFY_TOPIC not set, skipped ($Path)"; exit 0 }
if (-not (Test-Path $Path)) { Write-Host "notify-file: no such file: $Path"; exit 0 }
$full = (Resolve-Path $Path).Path
$name = [IO.Path]::GetFileName($full)
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
try {
    Invoke-RestMethod -Method Put -Uri "https://ntfy.sh/$topic" -InFile $full -Headers @{ Title = $Title; Filename = $name } -TimeoutSec 60 | Out-Null
    Write-Host "notify-file: sent (${name})"
} catch {
    # Fallback: Windows' built-in curl.exe (own TLS stack, IPv4 forced).
    $out = & curl.exe -4 -s -m 60 -o NUL -w "%{http_code}" -T $full -H "Title: $Title" -H "Filename: $name" "https://ntfy.sh/$topic" 2>&1
    if ("$out" -eq '200') { Write-Host "notify-file: sent via curl (${name})" } else { Write-Host "notify-file: failed ($($_.Exception.Message); curl: $out)" }
}
exit 0
