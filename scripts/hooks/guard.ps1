# PreToolUse guard for the Bash tool. Hook JSON arrives on stdin; exit 2 blocks.
# WHY: CLAUDE.md forbids commits on master, any push, and driving any emulator
# other than AutoFit_Fresh.

function Block([string]$reason) {
    [Console]::Error.WriteLine("BLOCKED by guard.ps1: $reason")
    exit 2
}

# Quote-aware split of a command line into statements (separated by ; & | newline),
# each a list of tokens. Quotes are removed, so "fix push button" stays one token.
function Get-Statements([string]$text) {
    $stmts = @(); $cur = @(); $sb = ''; $has = $false; $q = $null
    $chars = $text.ToCharArray()
    for ($k = 0; $k -lt $chars.Length; $k++) {
        $ch = [string]$chars[$k]
        if ($q) {
            if ($ch -eq '\' -and $q -eq '"' -and ($k + 1) -lt $chars.Length) { $k++; $sb += [string]$chars[$k] }
            elseif ($ch -eq $q) { $q = $null }
            else { $sb += $ch }
        }
        elseif ($ch -eq '"' -or $ch -eq "'") { $q = $ch; $has = $true }
        elseif ($ch -match '\s') {
            if ($has) { $cur += $sb; $sb = ''; $has = $false }
            if ($ch -eq "`n") { if ($cur.Count) { $stmts += ,$cur }; $cur = @() }
        }
        elseif ($ch -eq ';' -or $ch -eq '&' -or $ch -eq '|') {
            if ($has) { $cur += $sb; $sb = ''; $has = $false }
            if ($cur.Count) { $stmts += ,$cur }; $cur = @()
        }
        else { $sb += $ch; $has = $true }
    }
    if ($has) { $cur += $sb }
    if ($cur.Count) { $stmts += ,$cur }
    return ,$stmts
}

# Returns the git SUBCOMMAND of every git invocation: the first word after 'git'
# that is not an option (skipping -C dir, -c k=v, --git-dir x ...). Also looks inside
# bash -c / powershell -Command style wrappers.
function Get-GitSubcommands([string]$text, [int]$depth = 0) {
    $found = @()
    if ($depth -gt 3) { return ,$found }
    $withArg = @('-C', '-c', '--git-dir', '--work-tree', '--namespace', '--exec-path')
    $stmts = Get-Statements $text
    foreach ($st in $stmts) {
        $i = 0
        while ($i -lt $st.Count -and ($st[$i] -match '^\w+=' -or $st[$i] -in 'env', 'command', 'sudo', 'exec', 'call')) { $i++ }
        if ($i -ge $st.Count) { continue }
        $first = $st[$i]
        if ($first -match '(?i)(^|[\/])git(\.exe)?$') {
            $j = $i + 1
            while ($j -lt $st.Count -and $st[$j].StartsWith('-')) {
                if ($withArg -contains $st[$j]) { $j += 2 } else { $j++ }
            }
            if ($j -lt $st.Count) { $found += $st[$j].ToLower() }
        }
        elseif ($first -match '(?i)(^|[\/])(bash|sh|zsh|pwsh|powershell|cmd)(\.exe)?$' -or $first -eq 'eval') {
            for ($n = $i + 1; $n -lt $st.Count; $n++) {
                if ($st[$n] -match '\s') { $found += Get-GitSubcommands $st[$n] ($depth + 1) }
            }
        }
    }
    return ,$found
}

try {
    $in  = [Console]::In.ReadToEnd() | ConvertFrom-Json
    $cmd = [string]$in.tool_input.command
    $cwd = if ($in.cwd) { [string]$in.cwd } else { (Get-Location).Path }
} catch { exit 0 }          # unparseable input: nothing to inspect
if (-not $cmd) { exit 0 }

# ---- Rule 1: git ----
$subs = Get-GitSubcommands $cmd
if ($subs -contains 'push') {
    Block 'git push is never allowed on any branch; the owner pushes.'
}
if (@($subs | Where-Object { $_ -eq 'commit' -or $_ -eq 'merge' }).Count -gt 0) {
    if ($subs -contains 'checkout' -or $subs -contains 'switch') {
        Block 'branch switch and commit/merge in one command; run them separately.'
    }
    $branch = ''
    try { $branch = (& git -C $cwd branch --show-current 2>$null | Out-String).Trim() } catch {}
    if (-not $branch) { Block 'cannot determine the current branch (detached HEAD?); failing closed.' }
    if ($branch -eq 'master') { Block 'git commit/merge on master. Work on a spec/* branch.' }
}

# ---- Rule 2: adb serials ----
if ($cmd -match '(?i)\badb(\.exe)?\b|ANDROID_SERIAL') {
    # The AVD-name check itself is allowed; strip it so only other uses are judged.
    $rest = $cmd -replace '(?i)\badb(\.exe)?\s+-s\s+\S+\s+emu\s+avd\s+name\b', ''
    $serials = @()
    $serials += @([regex]::Matches($rest, '(?i)\badb(?:\.exe)?\s+-s\s+([^\s"'';|&]+)') |
        ForEach-Object { $_.Groups[1].Value })
    $serials += @([regex]::Matches($rest, '(?i)ANDROID_SERIAL\s*=\s*["'']?([^\s"'';|&]+)') |
        ForEach-Object { $_.Groups[1].Value })
    foreach ($s in ($serials | Select-Object -Unique)) {
        $name = ''
        try {
            $name = ((& adb -s $s emu avd name 2>&1 | Out-String) -split '\r?\n' |
                Where-Object { $_.Trim() } | Select-Object -First 1)
        } catch {}
        if ("$name".Trim() -cne 'AutoFit_Fresh') {
            Block "adb target '$s' is not AutoFit_Fresh (reported: '$("$name".Trim())'). Never drive other emulators."
        }
    }
}
exit 0
