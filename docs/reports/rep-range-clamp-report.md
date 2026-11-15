# Report: rep-range-clamp

Spec: `docs/rep-range-clamp-spec.md`. Date: 15 Nov 2026. Not committed. Schema change: none (Room stays v13). No AI change.

## 1. Result
A weighted exercise whose last set is outside the routine's rep range is now re-based into the range before readiness is
applied. Bench 110 kg x 1 in a "6-10 at RIR 1.5" routine now prescribes **87.5 kg x 6** on Green and Yellow (was 112.5 x 1),
75 x 6 on Red and 70 x 4 on deload.

**Deviation from the spec table (owner decision during planning).** The spec's rows A-D (91.25 / 91.25 / 77.5 / 72.5) assume
e1RM = 113.67, i.e. Epley applied to a single. The helper the spec says to reuse, `estimatedOneRepMax`, returns the weight
itself for 1 rep (110). The owner chose to reuse the helper unchanged, so:

| Case | Last set | Range, RIR | Readiness | Spec table | Implemented and tested |
|---|---|---|---|---|---|
| A | 110 x 1 | 6-10, 1.5 | Green | 91.25 x 6 | MAINTAIN, **87.5 x 6** (e1RM 110 -> 88.0) |
| B | 110 x 1 | 6-10, 1.5 | Yellow | 91.25 x 6 | MAINTAIN, 87.5 x 6 |
| C | 110 x 1 | 6-10, 1.5 | Red (single) | 77.5 x 6 | REDUCE_LOAD, 75 x 6 |
| D | 110 x 1 | 6-10, 1.5 | Red, deload | 72.5 x 4 | DELOAD, 70 x 4 |
| E | 60 x 15 | 6-10, 2.0 | Green | 63.75 x 10 | MAINTAIN, 63.75 x 10 (same) |
| F | 40 x 25 | 8-12, 2.0 | Green | 41.25 x 12 | MAINTAIN, 41.25 x 12 (same) |
| G | 100 x 8 | 6-10, 1.5 | all | unchanged | unchanged |
| H | 0 kg x 1 | 6-10 | Green | unchanged | unchanged |
| I | 110 x 1, simplified, beginner result | 6-10 | Green | unchanged | unchanged (beginner result) |

Spec section 4 says "about 90 kg x 6" in the preview; expect about 87.5 instead.

## 2. Files changed
| File | Change |
|---|---|
| `app/src/main/java/com/autofit/domain/overload/BodyweightOverload.kt` | `PrescribeOverloadUseCase.compute`: out-of-range check, re-base, snap base; new private `rebaseIntoRange`, `prescribeRebased`, `kgText`; import of `estimatedOneRepMax` |
| `app/src/main/java/com/autofit/domain/overload/BeginnerProgression.kt` | `plainRationale`: strips " at RIR n" so simplified mode never shows RIR in the new sentence |
| `app/src/test/java/com/autofit/domain/overload/RepRangeClampTest.kt` | new, 12 tests |
| `app/src/test/java/com/autofit/domain/readiness/DemoModeTest.kt` | 1 new preview test |
| `docs/training-principles.md` | one paragraph at the end of section 5 |
| `docs/reports/rep-range-clamp-report.md` | this report |

Not changed: `CalculateProgressiveOverloadUseCase`, `LoadableWeight.kt`, `HistoryMath.kt`, `AutoFitConstants.kt`, anything in
`data/` or `presentation/`, any existing test. `docs/report/design-changes.md` has no "bug fixes" section (sections 1-17),
so it was left alone as the spec says. `docs/demo-plan.md` section 3 was not filled in (see section 8).

## 3. Function changed and callers found
Function changed: `PrescribeOverloadUseCase.compute(...)` (private, reached only through `invoke`).

Callers of `PrescribeOverloadUseCase`:
- `presentation/workout/WorkoutViewModel.kt:284` (instance), `:597` `resolvePrescription`: the only production call on the
  Workout screen (routine exercises, added exercises and swaps all go through it).
- `domain/readiness/ScenarioPreview.kt:49` `buildScenarioPreview` (Demo mode scenario preview).
- `androidTest/.../perf/MathsTimingTest.kt:62` (timing only, 8 reps in 6-10, not affected).
- JVM tests: `ReviewFixesOverloadTest`, `LoadableWeightTest`, `BodyweightOverloadTest`, `BeginnerProgressionTest`, `RepRangeClampTest`.

`CalculateProgressiveOverloadUseCase` is constructed in production only by `PrescribeOverloadUseCase` (default argument) and
by `WorkoutViewModel:259`, which passes it straight into `PrescribeOverloadUseCase`. Nothing bypasses the entry point.

## 4. How the rule works
- Fires only when: not the bodyweight-reps path, no beginner result, `lastWeightKg > 0`, and `lastReps` outside `repMin..repMax`.
- `rebaseIntoRange`: source reps coerced to `1..E1RM_MAX_REPS`, e1RM from `estimatedOneRepMax`, target reps = last reps
  coerced into the range, weight = e1RM / (1 + (targetReps + targetRir) / 30), unrounded. The source RIR is ignored.
- Green / Yellow: `MAINTAIN`, weight rounded to 1.25 kg, reps = target reps, percent 0.
- Red / deload: the unchanged weighted rule runs on the re-based log; the re-base sentence is put in front of its sentence.
- Rationale (Green): "Last time was 110 kg x 1, outside the 6-10 rep range. Weight re-estimated for 6 reps at RIR 1.5."
  In simplified mode the " at RIR 1.5" part is removed.
- `computedWeightKg` still means the weight before the barbell snap.

## 5. Snap-direction answer
Before this change `toLoadableBarbellWeight` for `MAINTAIN` returns the base if loadable, otherwise the **nearest** loadable
weight (ties to the lighter). For a re-based `MAINTAIN` the snap now goes **down**: the largest loadable weight not above the
re-based weight (one expression in `compute` using the existing `loadableWeights`; `toLoadableBarbellWeight` and its tests are
untouched, so ordinary holds still use "nearest"). Example: re-based 88 kg, 20 kg bar, 1.25 kg plates -> 87.5, not 90.
`percentChange` after the snap is measured against the re-based weight (87.5 vs 88 = -0.6 %), not against 110.
Red / deload on a re-based set use the existing snap (nearest, and always below the re-based weight).

## 6. Beginner-rule answer (not changed)
`prescribeBeginner` can return reps above the range in one branch: Yellow from a real signal returns
`minReps.coerceAtLeast(repMin)`, which is floored at `repMin` but not capped at `repMax` (e.g. sets of 14 in an 8-12 range
hold at 14). Every other branch returns `repMin`, or `minReps + 1` capped at `repMax` with `minReps >= repMin`, so it stays in range.

## 7. Verify output (real, filtered)
`.\gradlew.bat assembleDebug testDebugUnitTest`:
```
BUILD SUCCESSFUL in 35s
```
Summed from `app/build/test-results/testDebugUnitTest/*.xml`:
```
tests=1169 failures=0 errors=0 skipped=0
RepRangeClampTest tests=12 failures=0
DemoModeTest tests=14 failures=0
```
1,156 existing + 13 new = 1,169 JVM tests, all passing. No existing test was edited or removed.

`.\gradlew.bat assembleDebug assembleDebugAndroidTest`:
```
BUILD SUCCESSFUL in 4s
```

## 8. Not verified
- **The 115 instrumented tests were compiled but not run.** Running them needs `adb install -r` of both APKs on
  emulator-5554; I did not install anything there.
- **Spec section 4 (owner emulator checklist) was not done**, so the four new preview values are not yet in
  `docs/demo-plan.md` section 3. With the owner's real history the values depend on the bar and plate settings.
- The Workout screen card was not looked at on a device. `PrescriptionInfo.previousWeightKg` is still the real last weight
  (110) while `percentChange` now refers to the re-based weight (0 %, or about -0.6 % after a barbell snap), so check how
  the card reads next to the new rationale in checklist step 2.

## 9. Choices beyond the spec
- 1-rep e1RM follows the existing helper (section 1), by owner decision.
- Snap-down for a re-based hold is done in `compute`, not by changing `toLoadableBarbellWeight`.
- `plainRationale` got one regex replace; needed because simplified-mode Red falls through to the weighted path.
- `repMax` is treated as at least `repMin` inside the new check, so a bad range cannot throw in `coerceIn`.
- One extra test each for the barbell Red snap and the simplified wording (not listed in the spec).
- Observation only: in simplified mode case I prescribes 110 kg x 6 ("work back up to 6 reps") from a 110 x 1 single; that
  is the beginner rule, which the spec puts out of scope.

## 10. Follow-up: card title and beginner rule (15 Nov 2026, not committed)

### 10.1 What changed
1. **Card title.** `OverloadRecommendation.rebasedFrom: RebasedFrom?` (new small class: `weightKg`, `reps`; default null) is set
   only by the re-base path. The ViewModel copies it into `PrescriptionInfo.rebasedRange` (the routine's real range), and
   `buildPrescriptionCallout` then returns the title **"Adjusted to the 6-10 rep range"** for Green, Yellow, Red and deload.
   The detail line is still the rationale, which carries the reduction sentence for Red / deload. "Same as last time: 110.0 kg"
   and "Down 15% from 110.0 kg" can no longer appear for a re-based prescription.
2. **Beginner rule.** `prescribeBeginner` now returns null when every set at the top weight is below `repMin`, so
   `PrescribeOverloadUseCase` re-bases instead of prescribing 110 kg x 6. Simplified mode, 110 x 1 in 6-10: Green and Yellow
   give MAINTAIN **87.5 x 6**, rationale "Last time was 110 kg x 1, outside the 6-10 rep range. Weight re-estimated for 6 reps."
   (no RIR). The Yellow-with-signal branch is now capped: `minReps.coerceIn(repMin, repMax)`.

### 10.2 Owner decisions taken at the STOP
The follow-up said to stop if an existing beginner test asserts the old "work back up" hold for a small miss. Three do, and
would have failed under the literal condition `minReps < repMin`:
- `BeginnerProgressionTest.green_aSetBelowTheBottom_holds` (60 kg x 10, 9, 10 in 10-12 -> hold 60 x 10)
- `BeginnerProgressionTest.hard_withAMissedSet_holds` (10, 8, 10 -> hold 60)
- `BeginnerProgressionTest.rationales_neverMentionRir` (uses 9, 10)

Decisions:
- The fall-through fires only when **every** top-weight set is below `repMin`. A miss on some sets keeps the existing hold.
  The three tests above are untouched and pass.
- In that fall-through (simplified, not Red) the re-base starts from the **top-weight set with the fewest reps**, not from the
  last logged set, so a lighter back-off set logged last does not hide it (60 x 4, 60 x 4, 50 x 10 in 8-12 -> 51.25 x 8 from
  60 x 4). Red keeps the last logged set, as before. Non-simplified users are unchanged.

### 10.3 Files changed in the follow-up
| File | Change |
|---|---|
| `domain/model/OverloadModels.kt` | `RebasedFrom`, `OverloadRecommendation.rebasedFrom` |
| `domain/overload/BodyweightOverload.kt` | `prescribeRebased` sets `rebasedFrom`; `compute` picks the top-weight source in the simplified fall-through |
| `domain/overload/BeginnerProgression.kt` | new `topSetBelowRange`; `prescribeBeginner` null return and Yellow cap; KDoc row |
| `presentation/workout/PrescriptionCallout.kt` | `PrescriptionInfo.rebasedRange`; range title in `buildPrescriptionCallout` |
| `presentation/workout/WorkoutViewModel.kt` | passes `rebasedRange` (one line in `resolvePrescription`) |
| `RepRangeClampTest.kt` | case I rewritten (my own test from section 2), +3 tests |
| `BeginnerProgressionTest.kt` | +2 tests, none edited |
| `PrescriptionCalloutTest.kt` | +2 tests, none edited |
| `docs/training-principles.md` | last sentences of the re-basing paragraph |

### 10.4 Verify output (real, filtered)
`.\gradlew.bat assembleDebug testDebugUnitTest`:
```
BUILD SUCCESSFUL in 36s
tests=1176 failures=0 errors=0 skipped=0
RepRangeClampTest tests=15 failures=0
BeginnerProgressionTest tests=30 failures=0
PrescriptionCalloutTest tests=18 failures=0
```
1,169 + 7 new = 1,176 JVM tests, all passing (1,156 original + 20 added across both rounds). The only compiler output was three
existing `rememberSwipeToDismissBoxState` deprecation warnings in `WorkoutScreen.kt` (not touched).

`.\gradlew.bat assembleDebug assembleDebugAndroidTest`:
```
BUILD SUCCESSFUL
```

### 10.5 Still not verified
- The 115 instrumented tests compile but were not run; nothing was installed on the emulator, as instructed.
- The spec section 4 emulator checklist and the values for `docs/demo-plan.md` section 3 are still the owner's.
- The new card title was unit-tested as text only; it was not looked at on a device.
- Simplified-mode Red with every top set below the range still works from the last logged set (existing Red path); with a
  lighter in-range back-off set logged last it is therefore not re-based. Left as is because Red rules were out of scope.
