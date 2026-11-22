# beginner-red-hold report (22 Nov 2026)

Spec: `docs/beginner-red-hold-spec.md`. Not committed. Schema change: none. Nothing touched in `data/`, `data/ai/`, model strings or `local.properties`. KMP rules: followed (the only new `domain/` import is `com.autofit.domain.workout.classifyRhrDeviation`, pure Kotlin).

## Plan (Step 1)
1. `Assessment.redFromSelfReportOnly` (`AssessReadinessUseCase.kt`).
2. `prescribeBeginner(holdOnRed)`, `PrescribeOverloadUseCase.invoke/compute(holdOnRed)`, long-break handling for the hold.
3. `WorkoutViewModel.resolvePrescription` passes `holdOnRed = simplified && assessment.redFromSelfReportOnly`.
4. Presentation: `prescriptionHeadline(beginnerHold)`, `historyEffectText(beginnerHold)`, `readinessHistoryRows`, `ReadinessScreen`, `TodayScreen`.
5. Tests: new `BeginnerRedHoldTest` (spec cases 1-13 and the truth table), additions to `ReadinessPresentationTest`, new `ReadinessHistoryHoldTest`, androidTest `BeginnerRedHoldFlowTest`.
6. Docs: CLAUDE.md §4, `training-principles.md`, `PROJECT_STATE.md`, `design-changes.md` DC 29.

## Changes
- `domain/readiness/AssessReadinessUseCase.kt`: `redFromSelfReportOnly`, as written in the spec.
- `domain/overload/BeginnerProgression.kt`: `holdOnRed` parameter (default false). Red with `holdOnRed` returns MAINTAIN at the top weight, reps `minReps` clamped to the range, with the new rationale. The no-history, zero-weight and top-set-below-range guards still run first.
- `domain/overload/BodyweightOverload.kt`: `holdOnRed` passed through. `applyLongBreak` is given YELLOW in place of RED only when `holdOnRed && beginner != null && readiness == RED`. This is the only place the long-break rule changed; the bodyweight-reps check is untouched.
- `presentation/workout/WorkoutViewModel.kt`: passes `holdOnRed`.
- `presentation/readiness/ReadinessPresentation.kt`, `ReadinessScreen.kt`, `TodayScreen.kt`: "Hold load and reps"; the deload volume card is hidden when held; history rows say "Loads held (based on how you felt)".
- Docs as listed in the plan.

## Verify (real output)
- `.\gradlew.bat assembleDebug testDebugUnitTest`: first run, 1443 tests, 3 failed. All three were my new tests, where I had asserted 9 reps on the unchanged -15 % rows. The code gives 33.75 kg x 10 reps, and the spec states only the kg for those rows. I changed the assertions to type and kg only (see below). No existing test failed.
- `.\gradlew.bat testDebugUnitTest` after the fix: `BUILD SUCCESSFUL`, all tests pass.
- `.\gradlew.bat compileDebugAndroidTestKotlin`: `BUILD SUCCESSFUL` (one deprecation warning for `createComposeRule`, same as the existing androidTests).

## Could not verify
- **The androidTest was NOT run.** `scripts\fresh-test.ps1 -Class com.autofit.ui.BeginnerRedHoldFlowTest` stopped with "AutoFit_Fresh is not running. Running emulators: none." I did not start an emulator. Please start AutoFit_Fresh and run that command. The Definition of done is not met until it passes.
- The spec's section 4 also asks for the Readiness screen headline in the end-to-end test. `BeginnerRedHoldFlowTest` covers only the Workout screen ("Same as last time", the new reason, 40 kg prefilled). The headline is covered by the JVM test `prescriptionHeadline(..., beginnerHold = true)`, not by UI.
- Owner emulator checklist (spec section 6) not run.

## Pre-approved test edits
None to existing tests. Existing tests were only added to (`ReadinessPresentationTest`: two assertions added inside the existing `deloadUsesConstants` test, no existing assertion changed; `ReadinessHistoryPresenterTest.kt`: new class appended). No existing test asserted a -15 % or deload result for a simplified Red with no Red RHR, so there was nothing to stop and list.

## Choices beyond the spec
- A history row that is a hold no longer carries `isDeload = true` (the "deload" TalkBack word and flag), because it was not a deload. The row's colour, "Fatigued" and reasons are unchanged.
- The ReadinessScreen deload card is hidden whenever `simplified && redFromSelfReportOnly`, not only when `isDeload`.
- Spec cases 8 and 9 are one test (`case8_9_notSimplified_stillCuts`): both reach the use case as "not simplified".
- Cut rows assert type and 33.75 kg only (see Verify).

## Known gaps (as the spec says)
- Bodyweight reps path still cuts reps x 0.85 / deload x 0.80 on a self-report Red.
- A history row from before a change of experience level may be worded by today's level (no schema change to store it).

## Write-up
**design-changes.md:** DC 29 is already appended (beginner Red hold: what, why, evidence, supervisor note). Report impact for Claude's report pass: Ch 4 Fig 4.6, Algorithm 4 (beginner block), Table 4.2; Ch 3 FR-04.

---

# UI follow-up (spec `docs/beginner-red-hold-ui-spec.md`, 22 Nov)

Presentation only. No schema, domain, `data/` or AI change. KMP rules: followed (nothing touched in `domain/`).

## Plan (Step 1)
1. `readinessLine(beginnerHold)` + `WorkoutUiState.readinessBeginnerHold` (set in `WorkoutViewModel`), passed by `WorkoutScreen`.
2. `ReadinessScreen`: button says "Choose today's workout" on a beginner hold.
3. `TodayViewModel`: no `Insight.DeloadDue` on a beginner hold.
4. Tests: `PrescriptionCalloutTest` (+1), new `TodayDeloadInsightTest` (2). Extend `maestro/beginner-red-hold.yaml`.

## Changes
- `workout/PrescriptionCallout.kt`: `readinessLine(..., beginnerHold = false)`; RED + hold gives "Red, holding weights today" whatever `isDeload` is.
- `workout/WorkoutViewModel.kt`, `workout/WorkoutScreen.kt`: `readinessBeginnerHold = simplified && assessed.redFromSelfReportOnly`, passed to `readinessLine`.
- `readiness/ReadinessScreen.kt`: "Start deload session" only when `isDeload` and not a beginner hold; same `onChooseWorkout` action.
- `today/TodayViewModel.kt`: `deloadDue = isDeload && !(simplified && redFromSelfReportOnly)`.
- `navigation/AutoFitNavHost.kt`: passes `settingsRepository` to the Today factory.
- `maestro/beginner-red-hold.yaml`: asserts the header line (hold vs Consistent), "Choose today's workout" and no "Start deload session".

## Verify (real output)
- `.\gradlew.bat assembleDebug testDebugUnitTest`: `BUILD SUCCESSFUL`, all tests pass. `PrescriptionCalloutTest` 25 tests, 0 failures; `TodayDeloadInsightTest` 2 tests, 0 failures.
- `scripts\fresh-test.ps1 -Class com.autofit.ui.BeginnerRedHoldFlowTest`: `OK (1 test)`, `PASS: 1 tests` on AutoFit_Fresh. This also closes the "androidTest not run" gap in the main report above (it was run now, on the build that includes this follow-up).
- `maestro/beginner-red-hold.yaml` on AutoFit_Fresh, `EXERCISE="Machine Triceps Dip"` (no history, typed path): `Flow executed successfully`, 115 commands (the earlier 109 plus the 6 new assertions). Device checked right before the run: only emulator is AutoFit_Fresh. No `clearState`; "Keep current routine" chosen every time, so no AI call.
- Earlier runs of the same flow before the extension (109 commands each, all passed): Machine Shoulder Press (typed path), Machine Chest Press (history, tick-only path), Machine Row (typed path). Maestro appears to count skipped `runFlow` branches, so equal counts do not prove which branch ran; the tick-only branch was passed but not independently confirmed.

## Pre-approved test edits
None to existing tests (only additions). `TodayViewModel` gained an optional constructor parameter `settingsRepository` (default null); no existing call site or test needed changing.

## Choices beyond the spec
- Spec 1.3 needs "simplified" inside `TodayViewModel`, which had no settings access. Chose an optional `settingsRepository` constructor parameter (Factory + NavHost pass it) and a small `simplified` flag updated from `combine(profile, settings)`, the same rule as `LocalSimplifiedMode`. With no settings repository (tests), "Show RIR (advanced)" is treated as off.
- Readiness button (spec 2.2) is not reachable from a pure function, so it is covered by the Maestro flow only (as the spec allows).

## Not changed (as the spec says)
Cardio (`prescribeCardio` keeps its Red/deload factor), set adjustment, the flag colour, "Fatigued", the reasons list, every non-simplified user.

## Write-up
**design-changes.md:** extend DC 29 with one line: "UI follow-up (22 Nov): Workout header says 'Red, holding weights today', the Readiness button says 'Choose today's workout', and the Today 'next session is a deload' insight is not shown for a beginner hold. Found by the Maestro run of the owner checklist; tests `readinessLine_beginnerHold...`, `TodayDeloadInsightTest`, `maestro/beginner-red-hold.yaml`."
