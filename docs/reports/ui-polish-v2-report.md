# ui-polish-v2 report

stacked on: spec/post-deload. Branch `spec/ui-polish-v2`. Autopilot evening run 23-24 Nov (OVERNIGHT rules). Risk: low (wording and layout).

## Plan
- Pure text functions first (JVM-tested), then the screens that call them: Today (`TodayFormat`, `TodayScreen`), Readiness
  (`ReadinessPresentation`, `ReadinessScreen`), Workout (`PrescriptionCallout`, `ReasonText`, `WorkoutScreen`, `WorkoutTimesSheet`), Session detail
  (`HistoryFormat`, `WorkoutDetailScreen`), Routines (`RoutineSelectionScreen`), Profile (`ProfileSetupScreen`), simplified twin (`SimplifiedMode`).
- Tests: `UiPolishV2Test` (spec §3 rows 1-10, 12 plus rule 14), androidTest `UiPolishFlowTest` (spec §4), `maestro/ui-polish-v2.yaml` (§5).
- Risks: existing assertions on replaced texts (rule 6) and Roborazzi goldens of screens whose words change; no number, readiness decision or
  saved value may change (spec §0).

## Changes (rule -> where)
| # | Rule | Change |
|---|---|---|
| 1 | Today caption | `readinessSignalsCaption` (+ simplified path): check-in is the only signal -> "You said: run down, heart rate not connected" |
| 2 | Readiness "Based on" | `rirBasedOnText` / `EffortWording.lastSessionEffort`: recent session, no effort -> "Last session: no effort typed (done as planned)" |
| 3 | One percentage | `buildPrescriptionCallout(reasonPercent)`: snapped INCREASE/REDUCE title "Up 2.5%, rounded to 82.5 kg for your plates"; `reasonText(percentInTitle)` drops the percent and the rounding sentence |
| 4 | Deload header | `targetSummary(deloadReps)`: "..., today: 4 reps (deload)" |
| 5 | Rest timer | `restAdjustLabel` "-5 s"/"+5 s", `restAdjustDescription` "Remove/Add 5 seconds" on the running timer and the rest dialog |
| 6 | Streak phrase | "fatigued days in a row" on the Readiness pill (`streakPillText`), deload card (`deloadExplanation`), Today insight, both Workout reasons |
| 7 | One number | pill and Workout reason both show the assessment's `consecutiveReds` (the ViewModel already copies it into the reason); unknown -> no number |
| 8 | No data | `stateHeadline(level, hasData)` "No data yet: holding steady"; `prescriptionHeadline(hasData)` "Holding loads" (not in simplified mode) |
| 9 | Session detail | `detailRirLabel`: PLANNED -> "as planned" instead of "RIR x" |
| 10 | This week | `weekCountText`: "16 workouts (goal 3)" past the goal; "2 of 3" unchanged |
| 11 | Routines | day cards one per row, full width |
| 12 | Finish sheet | `keepTrainingFirst(unticked, total)`: more than half unticked -> "Keep training" filled, "Finish" secondary |
| 13 | "as planned" | `labelMedium` (one step up), centred in the RIR column (same weights as the row) |
| 14 | Profile edit | top bar "Edit profile"; no "Your profile" title under it (`profileHeaderTitle`) |

## Gate output

### Failing tests first (commit 86c036d)
`16 tests completed, 13 failed` (r1b, r2b and r3 not-snapped are "unchanged" cases and pass). Failures, all for the right reason:
```
r1_checkInOnly_namesTheAnswer | expected "You said: run down, heart rate not connected" but was "Not enough data yet, loads held"
r1c_checkInOnly_simplified_namesItWithoutRir | Not enough data yet, loads held
r2_recentSessionNoTypedEffort | expected "Last session: no effort typed (done as planned)" but was "No session in the last 7 days"
r3_snappedIncrease_onePercentage | expected "Up 2.5%, rounded to 82.5 kg for your plates" but was "Up 3.1% from 80.0 kg"
r4_deloadHeader | AssertionError
r5_restControls | expected "-5 s" but was "-5"
r6_streakWording_isOnePhraseEverywhere | 3 fatigued sessions in a row
r7_oneStreakNumber | AssertionError
r8_noDataHeadline | expected "No data yet: holding steady" but was "Moderate fatigue"
r9_plannedSet_showsAsPlanned | expected "as planned" but was "RIR 2"
r10_weekCount | expected "16 workouts (goal 3)" but was "16 of 3"
r12_mostSetsUnticked_keepTrainingFirst | AssertionError
r14_profileEdit_oneTitle | expected "Edit profile" but was "Profile"
```

### Build + unit
`.\gradlew.bat assembleDebug testDebugUnitTest`: BUILD SUCCESSFUL, **unit total 1604, failures 0** (base 1588, +16).
After the r1 fixes: UiPolishV2Test 17 + UiPolishStreakViewModelTest 1 pass (full total in the regression below).
First run after the screens were wired: 7 failures, all expected (3 replaced texts, 4 Roborazzi goldens; see "Pre-approved test edits").

### androidTest (fresh-test)
```
Running: am instrument -w -e class com.autofit.ui.UiPolishFlowTest
com.autofit.ui.UiPolishFlowTest:...
Time: 28.156
OK (3 tests)
Log: docs\reports\test-runs\2026-11-24_0000-UiPolishFlowTest.txt
PASS: 3 tests
```

### Maestro (maestro-tester subagent): MAESTRO: PASS
`maestro/ui-polish-v2.yaml`, AutoFit_Fresh (only emulator), 58 commands, 1 flow attempt (two earlier MCP calls died before any command:
"Device server died"; the CLI run passed). Output lines (all COMPLETED, exit code 0):
```
Assert that "Demo mode: Deload" is visible
Assert that "[0-9]+ fatigued days in a row.*" is visible        (pill: "2 fatigued days in a row")
Assert that ".*fatigued sessions.*" is not visible
Assert that ".*Recovery session: [0-9]+ fatigued days in a row.*" is visible   (reason: "Demo: Recovery session: 2 fatigued days in a row")
Assert that "\+5 s" is visible   (also "-5 s", "Add 5 seconds", "Remove 5 seconds")
Assert that id: finish_sheet_keep is visible / id: finish_sheet_finish is visible
Assert that "Edit profile" is visible / "Your profile" is not visible
```
Not reachable on AutoFit_Fresh's data: the check-in-only caption (the device has effort history); covered by `UiPolishFlowTest`.
Screenshots: `docs/reports/screens/ui-polish-v2/ui-polish-v2-readiness-pill.png`, `ui-polish-v2-workout-reason.png`, `ui-polish-v2-rest-timer.png`.

### Regression (regression.ps1 -Quick, whole smoke suite: the diff touches presentation/common): NOT COMPLETE (emulator)
- 00:08 `regression.ps1 -Quick` started (build + unit passed: Maestro only starts after them). **Killed by Claude Code for low memory at
  about 00:49** during the 12th flow. Per-flow command status from `~/.maestro/tests/2026-11-24_000808/*/commands.json`: 11 flows with **no
  FAILED command** (only optional WARNED/SKIPPED steps): smoke-beginner-no-jargon, smoke-checkin, smoke-history, smoke-plates, smoke-progress,
  smoke-readiness-matrix, smoke-rotation, smoke-routine-editor, smoke-settings, smoke-swap-offline, smoke-today. Interrupted:
  smoke-workout-log-finish.
- Not restarted. Separately, after the review nit: `assembleDebug testDebugUnitTest` in the foreground: **unit total 1606, failures 0** (+18).
- smoke-workout-log-finish alone (foreground, 00:51): hung for 4.5 min on "Press Remote Dpad Right key" inside common/log-set.yaml; then
  `adb shell` timed out (rc 124): **the emulator froze** (DEVICE RULE). Row set to `stopped` (reason: emulator).

## Could not verify
- `maestro/smoke-workout-log-finish.yaml` (Workout log + finish; this spec changed the finish sheet's buttons, rule 12). The spec's own flow
  already checks the sheet (finish_sheet_keep primary, finish_sheet_finish present, Keep training closes it).
- Owner, after a cold boot of AutoFit_Fresh: `maestro test maestro/smoke-workout-log-finish.yaml`; if it passes, set row 14 to `review`.

### Docs
`docs/user-guide.md` (Readiness: no-data title, Today caption, streak wording, post-deload sentence), `docs/report/design-changes.md` DC 33 (rule 8), ch5 note.

## Review
- r1 (spec-reviewer, sonnet): FINDINGS, no must-fix. should-fix #1 a snapped LONG_BREAK_REDUCE kept "(-N%)" in the reason under a "Down N%"
  title (two percentages) -> `reasonText` honours `percentInTitle` for LONG_BREAK_REDUCE, new test `r3_snappedLongBreakReduce_onePercentage`.
  should-fix #2 nothing tied the Workout streak number to the assessment -> `UiPolishStreakViewModelTest` (real ViewModel + AssessReadinessUseCase,
  Demo Deload, saved log streak 1 on purpose: reason shows savedRedStreak + 1, the pill's number). Notes: #3 the Workout header line still says
  "Yellow, not enough data yet, holding loads" (consistent with rule 8; for simplified beginners progression is unchanged, pre-existing);
  #4 `NOT_ENOUGH_DATA_TEXT` can sit under "Last session: no effort typed" when `hasData` is false (left for a later spec); #5 smoke-readiness-matrix
  still asserts "Moderate fatigue" for a demo Yellow WITH data (stays valid; regression below). Fixed in f77d58c.
- r2: **CLEAN** (one test nit: `reason!!` -> `requireNotNull`, applied).

## Pre-approved test edits (CLAUDE.md §8: an assertion on UI text the spec explicitly replaces)
Spec line (rule 6): "Streak wording: one phrase, "fatigued days in a row", on the Readiness pill, the Readiness deload card, the Today deload
insight and both Workout reason lines".
- `app/src/test/java/com/autofit/presentation/readiness/ReadinessPresentationTest.kt:30` "Two red days in a row triggers a full deload." -> "Two fatigued days in a row trigger a full deload."
- `app/src/test/java/com/autofit/presentation/today/TodayFormatTest.kt:36` "Two red flags in a row: ..." -> "After fatigued days in a row, your next session is a deload." (rule 7: only the saved streak is known there, so no number)
- `app/src/test/java/com/autofit/presentation/workout/ReasonTextTest.kt:63` "2 tough days in a row" -> "2 fatigued days in a row"
- Roborazzi goldens re-recorded after checking the compare images (only the replaced words changed): `app/src/test/screenshots/today_no_data_{light,dark}.png`
  (rule 8: "No data yet: holding steady" / "Holding loads"), `readiness_beginner_hold_{light,dark}.png` (rule 6: "2 fatigued days in a row").

## Choices beyond the spec
1. Rule 8 effect line: simplified mode keeps "Hold load, add one rep", because a no-data Yellow does not freeze beginner progression
   (CLAUDE.md §4) and "Holding loads" would be untrue there. The headline is the same for everyone (DC 33).
2. Rule 3 covers REDUCE_LOAD too ("Down 15%, rounded to X kg for your plates"; reason "Lighter today: ..."), the other action whose percent
   the plates can change. The title percent is the rule's own (`PrescriptionReason.percent`).
3. Rule 1 applies only when the check-in is the ONLY signal (no heart rate, no effort); "heart rate not connected" means no reading, as the
   existing effort-only caption words it.
4. Rule 2's sentence is shared by the simplified twin (it contains no "RIR").
5. `UiPolishFlowTest` uses a real Red check-in assessment instead of "Demo Red": a demo assessment carries heart-rate and effort samples, so it
   can never show the check-in-only caption.

## Not in this spec
#11 long-streak guidance, #14 inline set-adjust card, #16 duplicate active routine, #21 card style, 48 dp tick target (spec §2 "later").
Review note from post-deload (r1 #4): wording of the rare re-based beginner-hold card, left for a later spec.

## KMP rules
Only presentation changed; the new text functions are pure Kotlin (no Android imports) and JVM-tested.

## Write-up
Design change: `docs/report/design-changes.md` DC 33 (rule 8, no-data headline wording; written). The other rules are wording/layout
fixes adopted from the heuristic review (ch5 note).
