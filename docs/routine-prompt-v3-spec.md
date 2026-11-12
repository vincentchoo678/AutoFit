# routine-prompt-v3 spec

Small follow-up to `docs/routine-prompt-spec.md`. **No schema change, no new dependency.** CLAUDE.md applies in full
(model strings untouched, `local.properties` never read, numbers only in `AutoFitConstants`).

## Why
Emulator logs (12 Nov): 3 of 5 generations needed the repair call. The first answer used rep ranges such as 8-15 (width 7), which the
hard rule rejects (width 2-6). The prompt itself suggests those ranges: three soft rep-range targets break the hard width rule.

## 1. Constants (`AutoFitConstants.kt`): soft ranges inside the hard limits
| Constant pair | Old | New |
|---|---|---|
| `HYPERTROPHY_ISOLATION_REPS_B_LOW/HIGH` | 12-20 | 12-18 |
| `BODYWEIGHT_EASY_REPS_A_LOW/HIGH` | 8-15 | 8-14 |
| `BODYWEIGHT_EASY_REPS_B_LOW/HIGH` | 12-20 | 12-18 |
Do not change the hard limits (`ROUTINE_MIN_REPS`, `ROUTINE_MAX_REPS`, `ROUTINE_MIN_REP_WIDTH`, `ROUTINE_MAX_REP_WIDTH`).
If any OTHER soft rep-range pair (`*_REPS_*_LOW` / `*_HIGH`, including the `BUILDER_*` defaults) breaks the hard limits, list it in the
report and do NOT change it.

## 2. Prompt and docs
- `ROUTINE_PROMPT_VERSION = 3`. The prompt text changes only through the constants (no wording change).
- `docs/training-principles.md`: update the hypertrophy table row (isolation "10-15 or 12-18") and the bodyweight line ("8-14 or 12-18");
  bump the version line to v0.5 with a one-line changelog entry ("soft rep ranges fitted inside the hard width rule").

## 3. Log the repair reason (DEBUG only)
In `CloudAiRepositoryImpl`, when a structure failure triggers the repair call, log `DEBUG repair: <note>` through an injectable `log`
lambda (default `Log.w` with tag `ClaudeAiClient`, guarded by `BuildConfig.DEBUG`), so it shows in the same logcat filter. The note is
the existing `repairNote(issues)` text only: no payload, no profile, no names beyond what the note already contains.

## 4. Tests (JVM)
- New `SoftTargetsConsistencyTest`: every soft rep-range pair used by the prompt (list them explicitly, including the three above) has
  low >= `ROUTINE_MIN_REPS`, high <= `ROUTINE_MAX_REPS` and width within `ROUTINE_MIN_REP_WIDTH..ROUTINE_MAX_REP_WIDTH`.
- `RoutinePromptTest`: version is 3; the prompt contains "12-18" and "8-14" and no longer "8-15" or "12-20".
- `CloudAiRepositoryRepairTest`: the repair path calls `log` once with the note; a first-try success does not log.
- Update the prompt report artifacts (`RoutinePromptReportTest`) as before.

## 5. Verification and report
`.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest`; install both APKs with `adb install -r`; run
`adb shell am instrument -w com.autofit.test/androidx.test.runner.AndroidJUnitRunner`. NEVER a Gradle `connected*` task.
Report in `docs/reports/routine-prompt-v3-report.md`. Do not commit.

## 6. Owner emulator checklist
1. `adb logcat -c` (clear), then keep `adb logcat -s ClaudeAiClient:W` open.
2. Generate 5 times with the same profiles as before (NEW / Home / PHYSICAL / 3 days, CONSISTENT / Gym / Hypertrophy / 4 days, and mixed).
3. Count `DEBUG http=200` lines per tap: expect mostly 1. Any repair now shows a `DEBUG repair: ...` line with the reason; send it.
4. Bodyweight exercises (push-ups, squats) show ranges like 8-14 or 12-18, never wider than 6.
