# long-break report

## Changes
- `AutoFitConstants`: `LAYOFF_HOLD_DAYS = 14`, `LAYOFF_REDUCE_DAYS = 28`, `LAYOFF_REDUCTION_PERCENT = -10.0f`.
- New `domain/overload/LongBreak.kt`: `daysBetween(completedAtMillis, nowMillis, zone)` (whole calendar days, never negative) and the two
  rationale sentences.
- `PrescribeOverloadUseCase` (`BodyweightOverload.kt`): new `daysSinceLast: Int? = null` (null = rule off). The rule runs after the readiness
  rule and before rounding / the barbell snap, via private `applyLongBreak`:
  - Green/Yellow, 14-27 days: `MAINTAIN` at the reference weight and reps ("Back after N days: same as last time today.").
  - 28+ days: `REDUCE_LOAD` 10 % from the reference weight, same reps ("Back after N days: load reduced 10% to ease back in.").
  - Re-based result: kept at 14-27 (already a hold); at 28+ the 10 % comes off the RE-BASED weight and the re-based sentence is kept first.
  - Beginner (simplified) result: same table from its top weight; wording has no "RIR".
  - Bodyweight reps path: from 14 days `MAINTAIN` the best-set reps, never a reduction. Red/deload unchanged everywhere; readiness level,
    saved row and streak are never touched.
- Data: new read-only DAO query `ExercisePerformanceDao.getPreviousSessionCompletedAt` (same subquery as `getPreviousSessionSets`);
  `WorkoutRepository.getPreviousSessionCompletedAt` with a default body (`= null`) so existing fakes still compile; impl in `WorkoutRepositoryImpl`.
  No schema change.
- `Assessment.isDemo` (default false, true only in `assessDemo`). `WorkoutViewModel.buildStateFor` passes `daysSinceLast = null` while it is
  true, otherwise `daysBetween(previous completed time, now, system zone)`; null when there is no previous session. `EditWorkoutViewModel` untouched.
  `ScenarioPreview` never passes the parameter, so the preview shows readiness rules alone.
- Tests: new `LongBreakTest` (15) and 3 `WorkoutViewModelTest` cases. Test helpers extended additively (`FakeWorkoutRepo.previousCompletedAt`,
  `viewModel(... signalOverride)`). No existing test asserted changed behaviour.
- Docs: `docs/PROJECT_STATE.md` section 7b (rule and "Demo mode skips it") and a paragraph in `docs/training-principles.md`.

## Verify (real output)
`.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest`: `BUILD SUCCESSFUL`; unit tests 1255 total, 0 failed (summed from the result
XML files; includes the tests of the earlier specs in the working tree). The androidTest sources compile (DAO query added) but were NOT run.

## Numbers (CONSISTENT, 3 x 40 kg x 10, range 8-12, RIR on target)
| Days | Green | Yellow | Red | Deload |
|---|---|---|---|---|
| 13 | 41.25 x 10 | 40 x 11 | 33.75 x 10 | 32.5 x 7 |
| 14 and 27 | MAINTAIN 40 x 10 | MAINTAIN 40 x 10 | 33.75 x 10 | 32.5 x 7 |
| 28 | REDUCE_LOAD 36.25 x 10 | same | 33.75 x 10 | 32.5 x 7 |
| null | 41.25 x 10 | 40 x 11 | 33.75 x 10 | 32.5 x 7 |
- **Rounding question answered:** the reduction uses the shared 1.25 kg round-to-nearest, so 36.0 becomes **36.25** (not 35).
- Bench 110 x 1 in 6-10 at 30 days, Green: re-based 88 kg, 10 % off = 79.2, rounded **78.75** kg (no plates configured; with plates the barbell snap
  rounds it down to a loadable weight).
- Pull-up 3 x 6 no load at 20 days, Green: MAINTAIN 6 reps (also at 90 days; at 13 days the normal +1 rep applies).
- Barbell with 2.5 kg minimum plates, 30 days Green: 35 kg (36 is not loadable; the reduction snaps down).

## Follow-up (owner request)
- `applyLongBreak` now sets `percentChange = actualPercentChange(reduced, held.weightKg)` instead of the constant, like the barbell path, so the card
  shows the real change after rounding (40 -> 36.25 is -9.4%, not -10%). The one test that asserted -10 (`days28_...`) now asserts -9.4; all weight
  assertions are unchanged. `testDebugUnitTest`: BUILD SUCCESSFUL, 1255 tests, 0 failed.

## Choices beyond the spec
- Days are whole calendar days in the device time zone (a session at 23:00 and a workout at 07:00 next day count as 1 day).
- For the beginner rule at 28+ days the reduction applies to every Green/Yellow result (including its "hold" outcomes), as the spec's table says.
- A re-based hold at 14-27 days keeps its original re-base sentence rather than the "Back after N days" one.

## Demo mode (as required)
While a Demo scenario is active the Workout screen passes `daysSinceLast = null` (via `Assessment.isDemo`), and the scenario preview never passes it,
so the demo shows the readiness rules alone. Also recorded in `docs/PROJECT_STATE.md` section 7b.

## Not verified
- Section 4 emulator checklist (needs the second emulator's clock moved 15 and 30 days): not run; no emulator touched.
- Card wording on a real screen ("Back after 15 days" appears as the reason line; the title is the existing "Same as last time" / "Down 10% from 40 kg").
- Nothing is committed.
