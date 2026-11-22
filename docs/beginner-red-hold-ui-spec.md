# Spec: beginner-red-hold-ui (no "deload" wording on a beginner hold)

Follow-up to `beginner-red-hold-spec.md`, same uncommitted change set (22 Nov). Found by the Maestro run of that spec's owner checklist.
`/implement-spec docs/beginner-red-hold-ui-spec.md`. Report: append a section "UI follow-up" to `docs/reports/beginner-red-hold-report.md`.
Schema change: no. Domain change: no (presentation only). Weights are already correct; only wording and one button change.

## 0. Ground rules
CLAUDE.md applies in full. Smallest change. Never weaken existing tests; existing assertions on the deload/reduce wording for
non-hold cases must stay as they are. The "beginner hold" condition is the one already used in `ReadinessScreen`/`TodayScreen`:
`simplified && assessment.redFromSelfReportOnly`.

## 1. Fixes
1. **Workout header** (`PrescriptionCallout.kt` `readinessLine`, shown by `WorkoutScreen.kt` ~437): add `beginnerHold: Boolean = false`.
   When `level == RED && beginnerHold`, return **"Red, holding weights today"** (whatever `isDeload` is). Add
   `readinessBeginnerHold` to the Workout UI state next to `readinessIsDeload`, set where `readinessIsDeload` is set
   (`WorkoutViewModel` ~412) from `simplified && assessed.redFromSelfReportOnly`.
2. **Readiness button** (`ReadinessScreen.kt` ~191): when beginner hold, the button reads **"Choose today's workout"** (as on a
   non-deload day), not "Start deload session". Same action as today's non-deload button.
3. **Today insight** (`TodayViewModel.kt` ~224): `deloadDue` is false when beginner hold, so `Insight.DeloadDue` is not shown.
4. Untouched: cardio (`prescribeCardio` keeps its Red/deload factor, a known gap), set adjustment (uses `isDeload` only on Green),
   the flag colour, "Fatigued", the reasons list, and every non-simplified user.

## 2. Tests (JVM)
- `readinessLine(RED, true, isDeload = true, beginnerHold = true)` and `(RED, true, isDeload = false, beginnerHold = true)` both give
  "Red, holding weights today"; the existing non-hold results are unchanged.
- Today: a simplified self-report Red with a saved streak (would be deload) produces no `Insight.DeloadDue`; a Consistent user with
  the same assessment still does.
- If the Readiness button text is reachable from a pure function, test it; otherwise cover it in the Maestro flow.

## 3. Verify
`.\gradlew.bat assembleDebug testDebugUnitTest`; `scripts\fresh-test.ps1 -Class com.autofit.ui.BeginnerRedHoldFlowTest` (must still
pass); re-run `maestro/beginner-red-hold.yaml` on AutoFit_Fresh and extend it to assert the header line and the Readiness button.
