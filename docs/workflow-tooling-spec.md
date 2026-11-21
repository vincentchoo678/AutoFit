# Spec: workflow-tooling (scripts, test-edit rules, perf split, write-up templates)

Written 18 Nov 2026 from the real files. **No app (Kotlin) code changes.** Scope: PowerShell scripts, `CLAUDE.md`,
`.claude/commands/implement-spec.md`, `.gitignore`, two new doc templates. Implement the parts in order.

Why: the pasted find-by-name block caused copy-paste errors (empty `$fresh`, wrong device, a stray file), emulator serials follow
START ORDER (so `emulator-5554` is not always Pixel_8), and Claude Code stopped on routine test edits during every Room spec.

## Facts read from the tree (do not re-derive)
- AVD names: `Pixel_8` = 462 real workouts (look only, except backed-up installs). `AutoFit_Fresh` = all testing.
  Identify a device ONLY by `adb -s <serial> emu avd name` (first line; the second line is `OK`). Never by serial.
- Perf tests already sit in their own package: `app/src/androidTest/java/com/autofit/perf/` (`QueryTimingTest`, `MathsTimingTest`).
  AndroidJUnitRunner supports `-e package com.autofit.perf` and `-e notPackage com.autofit.perf`, so NO test moves are needed.
- Functional androidTests: `data/local/{DaoRulesTest, ImportRulesTest, MigrationTest}`, `ui/{SmokeTest, PlateauFlowTest, StartingWeightFlowTest}`.
- Debug and release share `applicationId = "com.autofit"` (no debug suffix). A signed release APK cannot `install -r` over a debug install
  (signature mismatch). Release signing values come from `signingValue(...)` in `app/build.gradle.kts`; if absent the release APK is unsigned.
- Existing `scripts/monkey-check.ps1` protects the real emulator by serial (`$protected = 'emulator-5554'`): wrong since 18 Nov.
  Existing `scripts/perf-check.ps1` targets whatever single device is connected.
- `am instrument` returns exit code 0 even when tests fail: results must be parsed from its output
  (`OK (N tests)` or `FAILURES!!!` + `Tests run: N,  Failures: M`; also catch `INSTRUMENTATION_FAILED` / `Process crashed`).
- Backups go to `docs/private/` (already git-ignored). Backup method that is known to work (the redirect runs ON the device, so
  PowerShell cannot corrupt the binary): `adb -s <s> shell "run-as com.autofit cat databases/autofit.db > /sdcard/Download/<name>"` then `adb pull`.

## Part 1: shared helper `scripts/lib/AutoFitDevice.ps1` (dot-sourced by every script)
Functions, each small and commented:
- `Get-AdbPath`: same lookup as the existing scripts (PATH, then `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe`); throw if missing.
- `Get-EmulatorByAvd -Name <string>`: list `adb devices` lines matching `^emulator-\d+\s+device$`, ask each for `emu avd name`, return the
  serial whose trimmed first line equals Name exactly, or `$null`. Also return (or expose) the list of names actually running, for messages.
- `Assert-Booted -Serial <s>`: `getprop sys.boot_completed` must be `1`; otherwise wait up to 120 s polling every 3 s, then throw with
  "emulator <name> not fully booted: Cold Boot Now in Device Manager".
- `Assert-NotRealData -Serial <s>`: throw if that serial's AVD name is `Pixel_8`. Every script that installs, instruments, or sends input
  calls it (defence in depth even after a by-name lookup).
- Messages name the AVD, never only the serial. If the wanted AVD is not running, print which AVDs ARE running and
  "start <name> from Device Manager (one emulator at a time on 16 GB)". Use `Write-Host ... -ForegroundColor Red` and exit 1.

## Part 2: `scripts/fresh-test.ps1`
```
powershell -ExecutionPolicy Bypass -File scripts\fresh-test.ps1                      # functional suite (perf excluded)
powershell -ExecutionPolicy Bypass -File scripts\fresh-test.ps1 -Class com.autofit.ui.PlateauFlowTest
powershell -ExecutionPolicy Bypass -File scripts\fresh-test.ps1 -Perf                # perf package only
powershell -ExecutionPolicy Bypass -File scripts\fresh-test.ps1 -NoBuild             # skip Gradle, reuse built APKs
```
Steps: find `AutoFit_Fresh` by name → `Assert-NotRealData` → `Assert-Booted` → unless `-NoBuild`, `.\gradlew.bat assembleDebug
assembleDebugAndroidTest` (stop on non-zero exit) → `install -r` both APKs (stop on any `Failure`) → instrument:
- default: `-e notPackage com.autofit.perf`
- `-Class X`: `-e class X` (no package filter; X may be `Class` or `Class#method`)
- `-Perf`: `-e package com.autofit.perf`
- `-Class` and `-Perf` together: refuse with a message.
Tee the full instrument output to `docs/reports/test-runs/<yyyy-MM-dd_HHmm>-<label>.txt` (label = `full`, `perf`, or the short class name).
Print one result line: green `PASS: N tests` or red `FAIL: M of N` plus the failing test names (from lines `There was N failure` /
`N) testName(Class)`). Exit 0 on pass, 1 on fail or any error.
Hard rules in a header comment: never a Gradle `connected*` task, never `uninstall`, never `pm clear`, never touch Pixel_8.

## Part 3: `scripts/backup-real.ps1`
```
powershell -ExecutionPolicy Bypass -File scripts\backup-real.ps1                     # backup only
powershell -ExecutionPolicy Bypass -File scripts\backup-real.ps1 -InstallDebugApk    # backup, then install -r the debug APK
```
Steps: find `Pixel_8` by name (this is the ONLY script allowed to target it) → `Assert-Booted` → stamp `yyyy-MM-dd_HHmm` →
for each of `autofit.db`, `autofit.db-wal`, `autofit.db-shm`: check it exists (`run-as com.autofit ls databases/`); `-wal`/`-shm` are optional,
`autofit.db` missing is a hard stop → copy on-device to `/sdcard/Download/autofit-<stamp>.<suffix>` with the run-as redirect above →
`adb pull` into `docs/private/backup-<stamp>/` → compare local size with on-device size (`stat -c %s` on the sdcard copy); any mismatch or
0 bytes is a hard stop → delete the sdcard copies (`adb shell rm`) → print the folder and sizes in green.
`-InstallDebugApk`: only after a fully verified backup, `install -r app\build\outputs\apk\debug\app-debug.apk` (stop if the APK is missing;
do NOT build it here), then print "Open History: expect 462+ workouts. If not, STOP and bring this output to the design chat."
Never `uninstall`, never `pm clear`, never install the androidTest APK, never run instrument, never send input on Pixel_8.

## Part 4: `scripts/release-smoke.ps1`
Steps: `.\gradlew.bat assembleRelease` → find the release APK under `app\build\outputs\apk\release\`; if the filename contains `unsigned`,
STOP with "release APK is unsigned: add signing values (README, Signing a release build)" → verify with `apksigner verify --print-certs`
from the newest `%LOCALAPPDATA%\Android\Sdk\build-tools\*\apksigner.bat`; print the cert SHA-256 line (never print passwords) →
target `AutoFit_Fresh` by name (`Assert-NotRealData`, `Assert-Booted`) → `install -r`. If it fails with `INSTALL_FAILED_UPDATE_INCOMPATIBLE`
(debug install present), STOP and print: "AutoFit_Fresh has the debug build. Re-run with -ReplaceDebugOnFresh to uninstall it there
(AutoFit_Fresh test data only; Pixel_8 is never touched)." Only with that switch: `uninstall com.autofit` on AutoFit_Fresh, then install.
→ `logcat -c`, `am start -W -n com.autofit/.MainActivity`, wait 8 s → checks: `pidof com.autofit` non-empty; `logcat -b crash -d` has no
line containing `com.autofit` (ignore Bluetooth lines, an emulator quirk); `TotalTime` parsed → screenshot via
`adb exec-out screencap -p` to `docs/reports/release-smoke-<stamp>.png` → write `docs/reports/release-smoke-<stamp>.md`
(APK size, cert SHA-256, API level, TotalTime, PASS/FAIL per check). Remind at the end: re-install the debug build before the next fresh-test.

## Part 5: fix the two existing scripts
- `monkey-check.ps1`: dot-source the helper. Default target = `AutoFit_Fresh` by name (`ANDROID_SERIAL` no longer required). Remove
  `$protected = 'emulator-5554'`; use `Assert-NotRealData` instead. Set `$env:ANDROID_SERIAL` to the found serial inside the script so the
  rest of it is unchanged. Keep the airplane-mode warning and everything else.
- `perf-check.ps1`: add `-Avd` (default `AutoFit_Fresh`); find by name and use `-s` (or `$env:ANDROID_SERIAL`). It is read-only plus
  force-stop and swipes, so `-Avd Pixel_8` is ALLOWED here (History scroll needs the real data); print which AVD it ran on in the results file.

## Part 6: `CLAUDE.md`
- Section 5, Instrumented tests bullet: keep the `connected*` ban word for word; replace the manual install/instrument sentence with
  "Use `scripts\fresh-test.ps1` (AutoFit_Fresh only, by AVD name). Perf tests (`com.autofit.perf`) run separately with `-Perf`.
  Real-data backups only with `scripts\backup-real.ps1`. Never address an emulator by serial number."
- New section 8 (append, do not renumber others):
```
## 8. Test edits during a spec

Pre-approved (make the edit, then list each one in the report under "Pre-approved test edits" with file, line and a one-line reason):
- MigrationTest: adding the new version to the migration chain or the expected latest version when the spec bumps the Room version.
- A fixture or test that contradicts itself or the current code for reasons unrelated to the spec's behaviour (wrong constant copied, stale id).
- Signature-only changes: a renamed or added parameter, a moved import, a constructor gaining a dependency the spec adds.
- An assertion on UI text or a message that the spec explicitly replaces (quote the spec line in the report).

STOP and ask (do not edit) when an existing assertion about BEHAVIOUR would change: a number, a decision, an ordering, a flag, a
saved value, or a test being removed or skipped.

Bug-fix specs: first add a regression test that FAILS on the current code, show that failure in the report, then fix.

Definition of done for every spec: build + unit tests pass, the spec's androidTest passes via fresh-test, and the report has a
"Write-up" section: a draft design-changes.md section for behaviour or design changes, or a draft row for docs/defects.md for a bug fix.
```

## Part 7: `.claude/commands/implement-spec.md`
Keep the frontmatter and the existing text. Append two sentences: "Follow CLAUDE.md section 8 for test edits: make pre-approved edits and
list them in the report; STOP before any behaviour-assertion change. The report must end with the Write-up section described there."

## Part 8: templates and `.gitignore`
- `docs/defects.md`: title, one-paragraph purpose (defects found by testing and the bug hunt, with regression evidence), and an empty table
  `| ID | Found (date, how) | Symptom | Cause | Fix commit | Regression test |`. IDs `D-01`, `D-02`, ...
- `docs/dev-log.md`: title, one-paragraph purpose (AI-use disclosure required by the module), and an empty table
  `| Date | Tool / chat | What the AI did | What the owner checked | Commit |`.
- `.gitignore`: add `/docs/reports/test-runs/` (raw logs; summaries go into the report).

## Verify (Claude Code runs these)
1. PowerShell parse check of every new or changed script, no execution:
   `powershell -NoProfile -Command "$e=$null; [void][System.Management.Automation.Language.Parser]::ParseFile('<path>',[ref]$null,[ref]$e); if($e){$e; exit 1}"`
2. `grep` that no script contains `emulator-5554`, `connected`, `pm clear`, `local.properties`, or a literal serial, and that only
   `backup-real.ps1` and `perf-check.ps1` mention `Pixel_8` outside `Assert-NotRealData`.
3. `.\gradlew.bat testDebugUnitTest` still passes (1,426), to prove nothing in the app moved.
Do not run any script against an emulator; the owner does that.

## Owner checklist (after the report is approved)
1. Start AutoFit_Fresh only. `scripts\fresh-test.ps1 -Class com.autofit.ui.PlateauFlowTest` → PASS: 3 tests.
2. `scripts\fresh-test.ps1` → full functional suite passes; the `test-runs` file exists. Then `-Perf` → perf tests run alone.
3. Safety: close AutoFit_Fresh, start Pixel_8, run `scripts\fresh-test.ps1 -NoBuild` → it must refuse (AutoFit_Fresh not found, lists Pixel_8).
   Then `scripts\monkey-check.ps1` → must refuse.
4. On Pixel_8: `scripts\backup-real.ps1` → new `docs\private\backup-<stamp>\` with a non-zero `autofit.db`.
5. Release smoke later (with the release build task). Commit: `git add scripts CLAUDE.md .claude/commands docs/defects.md docs/dev-log.md
   docs/workflow-tooling-spec.md docs/reports/workflow-tooling-report.md .gitignore` + `git commit -m "Tooling: fresh-test, backup-real,
   release-smoke scripts; test-edit rules; perf split"` + push.
