# Report: workflow-tooling

Implemented 18 Nov 2026 ~15:40 MYT by the design chat (Claude, cloud) writing straight into the project folder through the laptop
bridge, NOT by local Claude Code: the owner was away from the laptop. Nothing committed, nothing installed, no emulator touched.

## Changes
| File | Change |
|------|--------|
| `scripts/lib/AutoFitDevice.ps1` | NEW. `Stop-AutoFit`, `Get-AdbPath`, `Get-AvdName`, `Get-RunningEmulators`, `Get-EmulatorByAvd` (exact, case-sensitive name), `Assert-Booted` (120 s), `Assert-NotRealData`. `$RealDataAvd = 'Pixel_8'`, `$TestAvd = 'AutoFit_Fresh'`. |
| `scripts/fresh-test.ps1` | NEW. `-Class`, `-Perf`, `-NoBuild`; default `-e notPackage com.autofit.perf`; log to `docs/reports/test-runs/`; PASS/FAIL line parsed from output; exit 0/1. |
| `scripts/backup-real.ps1` | NEW. Pixel_8 by name; db/wal/shm copied on-device, pulled, sizes compared, sdcard copies removed; `-InstallDebugApk` only after a verified backup. |
| `scripts/release-smoke.ps1` | NEW. assembleRelease, unsigned check, `apksigner verify --print-certs`, install on AutoFit_Fresh, `-ReplaceDebugOnFresh`, launch, pid + crash-buffer + TotalTime checks, screenshot, `release-smoke-<stamp>.md`. |
| `scripts/monkey-check.ps1` | `emulator-5554` gate and the `ANDROID_SERIAL` requirement removed; targets AutoFit_Fresh by name, `Assert-NotRealData`, sets `ANDROID_SERIAL` itself. Rest unchanged. |
| `scripts/perf-check.ps1` | `-Avd` (default AutoFit_Fresh, Pixel_8 allowed); by-name lookup; AVD written into the results file. |
| `CLAUDE.md` | Section 5 instrumented bullet points to the scripts (connected* ban kept word for word); new section 8 (test edits, bug-fix rule, definition of done). |
| `.claude/commands/implement-spec.md` | Two sentences appended (CRLF kept). |
| `docs/defects.md`, `docs/dev-log.md` | NEW templates. |
| `.gitignore` | `/docs/reports/test-runs/`. |

## Choices beyond the spec
1. `$ErrorActionPreference = 'Continue'` in the new scripts (and during device lookup in monkey/perf, then back to `'Stop'`):
   Windows PowerShell 5.1 turns redirected adb stderr into terminating errors under `'Stop'`. Failures are checked explicitly instead
   (`$LASTEXITCODE`, `Success` in install output, parsed test result).
2. `backup-real.ps1` force-stops `com.autofit` before copying, so nothing writes to the db/WAL between the three copies.
3. `release-smoke.ps1` saves the screenshot on the device and pulls it, instead of `adb exec-out screencap -p > file`, which PowerShell 5.1
   would corrupt (it re-encodes piped bytes).
4. `fresh-test.ps1` gives a specific message on `INSTALL_FAILED_UPDATE_INCOMPATIBLE` (release build left on AutoFit_Fresh), with the
   one-line uninstall for AutoFit_Fresh. It never uninstalls by itself.
5. `fresh-test.ps1` treats `OK (0 tests)` as FAIL (a mistyped `-Class` would otherwise "pass").

## Verify output
NOT RUN on Windows: the bridge sandbox is Linux with no PowerShell, adb or Android SDK. Done instead (Linux, static):
- No non-ASCII characters in any script (PowerShell 5.1 misreads UTF-8 without BOM).
- `emulator-5554`, `pm clear`, `connected*`: only in comments. `local.properties`: none.
- `Pixel_8` outside the helper: only comments/messages, plus the targeting in `backup-real.ps1` (via `$RealDataAvd`) and `perf-check.ps1 -Avd`.
- Braces balanced in every script; parentheses balanced except one literal `\)` inside a regex in fresh-test.ps1 (expected).
- `gradlew testDebugUnitTest`: not run; no Kotlin, Gradle or resource file changed.

**Owner, step 0 at the laptop** (parse check, no execution; prints nothing when OK):
```
Get-ChildItem scripts -Recurse -Filter *.ps1 | ForEach-Object { $e=$null; [void][System.Management.Automation.Language.Parser]::ParseFile($_.FullName,[ref]$null,[ref]$e); if ($e) { "$($_.Name):"; $e } }
```
Then the owner checklist in `docs/workflow-tooling-spec.md` (fresh-test PlateauFlowTest, full, -Perf, refusals with only Pixel_8
running, backup-real). Release smoke waits for the release-build task.

## Could not verify
- Real behaviour of every script on Windows PowerShell 5.1 and against real adb output (the owner checklist covers this).
- `apksigner.bat` location and output format (release-smoke, later).

## Pre-approved test edits
None (no tests touched).

## Write-up
Not a design change or a defect. Draft `docs/dev-log.md` row:
| 18 Nov 2026 | Design chat (Claude, cloud, via laptop bridge) | Wrote workflow-tooling spec and implemented it (scripts, CLAUDE.md section 8, templates) | Parse check + owner checklist (fill in) | (fill in) |

Report chapter (testing/method): one paragraph on test tooling: device identified by AVD name, perf timings separated from functional
tests, verified backups before real-data installs, regression test first for every bug fix.

## Note
`docs/private/.probe-delete-me` is an empty file from a write test (git-ignored). Delete it whenever convenient.
