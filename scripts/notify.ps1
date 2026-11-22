<#
 Phone notification through ntfy (https://ntfy.sh, free, no account). Silent if the topic isn't set.
 One-time setup: install the ntfy app on the phone, subscribe to a long random topic name, then in PowerShell:
   [Environment]::SetEnvironmentVariable('AUTOFIT_NTFY_TOPIC', 'autofit-<long-random-string>', 'User')
 Usage: powershell -ExecutionPolicy Bypass -File scripts\notify.ps1 -Title "Ship card" -Message "why-this-weight ready" [-Priority high]
#>
param([Parameter(Mandatory)][string]$Message, [string]$Title = 'AutoFit pipeline', [ValidateSet('min','low','default','high','urgent')][string]$Priority = 'default')
$topic = [Environment]::GetEnvironmentVariable('AUTOFIT_NTFY_TOPIC', 'User')
if (-not $topic) { $topic = $env:AUTOFIT_NTFY_TOPIC }
if (-not $topic) { Write-Host "notify: AUTOFIT_NTFY_TOPIC not set, skipped (${Title}: ${Message})"; exit 0 }
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
try {
    Invoke-RestMethod -Method Post -Uri "https://ntfy.sh/$topic" -Body $Message -Headers @{ Title = $Title; Priority = $Priority } -TimeoutSec 30 | Out-Null
    Write-Host "notify: sent (${Title})"
} catch {
    # Fallback: Windows' built-in curl.exe (own TLS stack, IPv4 forced).
    $out = & curl.exe -4 -s -m 30 -o NUL -w "%{http_code}" -H "Title: $Title" -H "Priority: $Priority" -d $Message "https://ntfy.sh/$topic" 2>&1
    if ("$out" -eq '200') { Write-Host "notify: sent via curl (${Title})" } else { Write-Host "notify: failed ($($_.Exception.Message); curl: $out)" }
}
exit 0
