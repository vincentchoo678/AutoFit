# set-adjust report

## Changes
- `AutoFitConstants`: `SET_ADJUST_HARD_RIR_GAP = 1.0f`, `SET_ADJUST_EASY_RIR_GAP = 2.0f`, `SET_ADJUST_DOWN_PERCENT = -5.0f`,
  `SET_ADJUST_UP_PERCENT = 2.5f`, `SET_ADJUST_MAX_STEPS = 2`.
- New `domain/overload/SetAdjustment.kt`: `AdjustDirection`, `SetAdjustment(direction, newKg, reason)` and
  `suggestSetAdjustment(...)` exactly per the spec (null for no remaining sets, kg <= 0 or 2 steps used; DOWN wins; reps never change;
  barbell snaps to loadable weights via `loadableWeights`). Pure Kotlin, float-safe edges ("gap exactly 1.0 / 2.0").
- `WorkoutViewModel`: `ActiveExerciseUiState` gained `setAdjust` (`PendingSetAdjust(setNumber, adjustment)`), `adjustSteps`, `adjustDismissed`.
  `onToggleSet` calls the function after a working tick with the values actually saved (typed RIR is passed as null in simplified mode, so only the
  reps rule can fire). A new tick replaces any pending suggestion; unticking the causing set clears it. New `onApplySetAdjust` writes the new kg as
  real text into every NOT-done row (blank rows too, via `withField`) so no grey ghost can override it, adds a step, refreshes warm-ups.
  New `onDismissSetAdjust` silences the exercise for the workout. Nothing new is saved: adjusted sets log as ordinary sets when ticked.
- UI (`WorkoutScreen.kt`, `WorkoutRowOps.kt`): `setAdjustPrompt` text ("That set was harder than planned. Lower the remaining sets to 82.5 kg?")
  and `SetAdjustPrompt` under the prescription card with Apply / Dismiss (48 dp minimum height, one merged TalkBack description naming both actions).
  `WorkoutActions` gained two callbacks with `{}` defaults, so `EditWorkoutScreen` compiles unchanged and never shows a suggestion.
- Tests: new `SetAdjustmentTest` (16: spec cases 1-11, barbell up, no load, DOWN wins, simplified, wording) and 8 `WorkoutViewModelTest` cases (Apply only
  not-done sets, later tick logs the applied weight not a ghost, blank row gets it, Dismiss, untick/replace, max 2 steps, raise on Green but not Yellow,
  warm-up never, simplified no "RIR"). `viewModel()` test helper got an optional `level` parameter (additive). No existing test asserted changed behaviour.

## Verify (real output)
`.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest`: `BUILD SUCCESSFUL`; unit tests 1279 total, 0 failed (summed from the result XML files;
includes the earlier specs' tests in the working tree). androidTest sources compile, were NOT run.

## Pending suggestion and process death
The suggestion lives in the ViewModel UI state only. If the process dies mid-workout it is lost (acceptable per the spec); sets already ticked are saved and
resume as usual. Cardio ticks use `onToggleCardio` and edit mode uses `EditWorkoutViewModel`; neither calls the function, so neither can suggest
(structural, so no separate cardio or edit-mode test was added).

## How the next session treats a session adjusted down (numbers from the existing code; rules NOT changed)
Example: bench, range 6-10, target RIR 1.5. Session: 87.5 x 6 at RIR 0, then 82.5 x 6, 82.5 x 6 (run through the real `referenceSet` and
`PrescribeOverloadUseCase` in a throwaway probe test, since deleted).
- **Reference set:** top weight 87.5 is the only set at that weight, so the reference is **87.5 x 6 at RIR 0**. The two lighter 82.5 sets are ignored.
- **Readiness RIR signal** (mean of achieved - target over the session): later sets at RIR 1.5 -> (-1.5 + 0 + 0) / 3 = **-0.5** (Yellow side);
  later sets at RIR 0.5 -> **-1.17** (Red).
- **Next prescription from that reference:** Green -> INCREASE_LOAD **90 x 6** (+2.5%); Yellow -> MAINTAIN **87.5 x 6**; Red -> REDUCE_LOAD **75 x 6** (-15%).
- **Consequence for the owner to decide:** because the reference is the heaviest set, the one that was too hard sets the next target (87.5, or 90 on a Green
  day), not the 82.5 the user actually trained at. The rep-in-range rule keeps the 87.5 x 6 set (6 is in 6-10) as the reference. Not changed here, as the spec says.

## Choices beyond the spec
- DOWN is not gated by readiness (the spec's DOWN condition has none); UP is Green-only and never in a deload.
- Barbell DOWN needs a loadable weight strictly below the logged weight; if none exists (already at the bar) there is no suggestion.
- `refreshWarmups()` runs after Apply, in case set 1 was not ticked and the working weight changed.
- The Plates sheet needs no code: it reads the first row's weight when opened, and Apply happens outside the sheet.

## Not verified
- Section 5 emulator checklist (second emulator), 48 dp touch targets, and TalkBack reading of the prompt: not run, no emulator touched.
- Nothing is committed.
