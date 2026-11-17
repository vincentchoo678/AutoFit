# weight-steps report

Spec: `docs/weight-steps-spec.md` (run 5 of 9). Not committed. No schema change.

## Result
- `.\gradlew.bat assembleDebug testDebugUnitTest`: BUILD SUCCESSFUL.
- Unit tests: 1315 run, 0 failed, 0 skipped, 0 errors. New: 27 in `LoadableWeightTest` (4 new), `WeightStepForTest` 7, `WeightStepsTest` 11, `SettingsRepositoryTest` 11 (1 new).
- No existing test was changed, weakened or deleted. No existing test asserted the barbell up-snap, so the "STOP and list" condition did not arise.
- Prerequisites: progression-fix, long-break, set-adjust (and overshoot-hold) are all in git log, so nothing was skipped.

## Changes by part
1. **Barbell hold never rounds up (2b)**: `LoadableWeight.kt` `toLoadableBarbellWeight`, MAINTAIN / INCREASE_REPS: the last weight if loadable, else the largest loadable weight below it (else the old `nearest` as a safety net). INCREASE_LOAD, REDUCE_LOAD, DELOAD untouched. Tests (bar 20, plates 20/10/5/2.5): 88.75 -> 85, 87.5 -> 85, 90 -> 90, and INCREASE_REPS 88.75 -> 85.
2. **Settings**: `AppSettings.dumbbellStepKg` / `machineStepKg` (Float, default 1.25) plus setters on `SettingsRepository`; stored in SharedPreferences (`dumbbell_step_kg`, `machine_step_kg`); values outside the option lists are ignored on write and on read. Options in `AutoFitConstants` (`DUMBBELL_STEP_OPTIONS_KG` 1.25/0.5/1/2/2.5, `MACHINE_STEP_OPTIONS_KG` 1.25/2.5/5). Two chip rows added under "Plates you have" in `SettingsScreen.kt` (dumbbell options are shown in ascending order, the default is still 1.25). `FakeSettings` updated.
3. **`weightStepFor(exercise, settings)`** in new `domain/overload/WeightStep.kt`. Decided from `requiredEquipment` (`equipmentType` is only a display label). Order: `BARBELL` -> default 1.25 (plate path owns rounding); else `DUMBBELLS` -> dumbbell step; else `CABLE_STATION` or `MACHINES` -> machine step; else (KETTLEBELL, RESISTANCE_BANDS, bodyweight/empty) -> default. Custom exercises store `requiredEquipment` the same way, so the same rule applies.
4. **Step threaded through**: `CalculateProgressiveOverloadUseCase` (Green, Red, deload), `PrescribeOverloadUseCase.invoke(stepKg = ...)` -> long-break cut, re-base hold, Green stall guard ("one step"), `prescribeBeginner(step = ...)`, `suggestSetAdjustment(stepKg = ...)`. Callers: `WorkoutViewModel` (`resolvePrescription` and the set-adjust call) and `ScenarioPreview` (`PreviewExercise.stepKg`, set from `weightStepFor`) so the Demo preview and the Workout screen use the same step. All new parameters default to 1.25, so existing callers and tests are unchanged.
5. **Tests** for the spec section 3 table, all passing: dumbbell 2 (42x10, 20x11, 22x8, 34x10, deload 32x7), machine 5 (60x11, 65x8, 50x10), plus a regression test that omitting the step equals passing 1.25 over every readiness level and 12 load/rep combinations, and a 100x10 Green -> 102.5 check.

## Choices beyond the spec
- Red, deload and long-break cuts are clamped with `min(result, previous weight)` so a large step can never round a "cut" above the previous weight (spec: "never above the previous weight"). With the 1.25 default this is a no-op.
- Cuts and the re-base hold still round to NEAREST (as today), not strictly down. The spec lists them as "(down)" but also demands identical behaviour at defaults, and existing tests/behaviour use nearest for non-barbell lifts. With a large step a re-based hold on a dumbbell can therefore land slightly above its estimate. Say if you want strict floor for non-default steps.
- Barbell lifts keep the default step in the stall guard (spec: barbell unchanged), so a barbell Green stall at the top of the range still adds a raw 1.25 as before.
- Warm-ups (`Warmups.kt`, `stepKg = 1.25`) are not in the spec's list and were left alone.
- Dumbbell weight interpretation (per dumbbell vs total) is unchanged: the app stores and prescribes whatever the user logs.

## Not verified
- Owner emulator checklist (spec section 4): not run (no emulator interaction, no `connected*` task). The Settings UI was compiled but not looked at on a device.
- One run of the unit tests early in the session failed `WorkoutViewModelTest.finish_manualTimes_today_savesOneReadinessRow` (`expected:<1> but was:<0>`). It builds its times from "start of today" and the date had just rolled past midnight; it passed on every later run with no change to that area. I treat it as a time-of-day flake, not caused by this spec, but I did not prove the root cause.
