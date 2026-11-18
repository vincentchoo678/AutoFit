# Report: starting-weight (spec 9 of 9)

Not committed. No Room change, no AI change, nothing in `data/ai/`. The AI never sees or gives a weight; the estimate is local maths.

## Verify (real output)
- `.\gradlew.bat assembleDebug` after each part: no `e:` lines.
- `.\gradlew.bat testDebugUnitTest`: BUILD SUCCESSFUL. Summed from the result XML: **1426 tests, 0 failures** (baseline before this spec: 1402; 24 new).
  New: `StartingWeightTest` (13), 3 in `PrescriptionCalloutTest` (plus 1 updated assertion), 8 in `WorkoutViewModelTest`.
- `.\gradlew.bat assembleDebug assembleDebugAndroidTest`: compiled with no errors; `app-debug-androidTest.apk` rebuilt.
  `StartingWeightFlowTest` has NOT been executed on any device or emulator (build only, as specified).

## Existing test changed (listed as the spec requires)
`PrescriptionCalloutTest.firstTime_isNeutral` asserted `Neutral("First time: enter a starting weight")`. The spec replaces that
text, and the owner chose to UPDATE the assertion (not delete it). It now expects
`Neutral("First time: pick a weight you could lift for about 14 reps.")` (default `repMax` 12, so 14). Nothing else was edited.

## Changes
- `AutoFitConstants`: `STARTING_LOOKBACK_DAYS = 90`, `STARTING_ESTIMATE_FACTOR = 0.8f`.
- `HistoryMath.kt`: `weightForReps(oneRepMax, reps: Double)`, the inverse of `estimatedOneRepMax` (same Epley formula, next to it).
- `WeightStep.kt`: `EquipmentClass` + `equipmentClassOf(exercise)` (from `requiredEquipment`, barbell first); `weightStepFor` is now
  written on top of it with identical results (`WeightStepForTest` passes unchanged).
- New `domain/overload/StartingWeight.kt`: `RelatedLift`, `StartingSuggestion`, `relatedLifts(...)`, `suggestStartingWeight(...)`.
  Related = same `primaryMuscleGroup`, same equipment CLASS, same `isCompound`; not the target, not cardio, not bodyweight; best e1RM
  from workouts finished in the last 90 days (imported sessions included). Base = lowest e1RM x 0.8, inverted at `repMin + targetRir`
  reps, rounded DOWN to the step (barbell: largest loadable with the user's plates, never below the bar); below one step or the bar -> null.
- `PrescriptionCallout.kt`: `Neutral(text, hasSuggestion)`, `buildPrescriptionCallout(..., suggestion, repMax)`.
  With: "First time. Suggested start: 30 kg x 8, estimated from your Dumbbell Curl." Without: "First time: pick a weight you could lift for
  about N reps." (N = `repMax + 2`). Bodyweight text and non-first-time callouts unchanged. Same text in simplified mode.
- `WorkoutViewModel`: `ActiveExerciseUiState.startingSuggestion`, computed in `buildStateFor` only when the exercise is first-time and not
  bodyweight/cardio and a history repository is present; `onUseStartingWeight(i)` writes real kg and reps text into every not-done row
  (blank rows included) and refreshes the warm-ups. `WorkoutScreen`: `Use` button in the neutral card, `WorkoutActions.onUseStartingWeight`.
- Tests: `StartingWeightTest`, `PrescriptionCalloutTest`, `WorkoutViewModelTest`; androidTest `StartingWeightFlowTest`.

## Choices beyond the spec
- `suggestStartingWeight` has no `repMax` parameter (the maths does not use it); it takes `loadable: LoadableSettings?` (non-null for a barbell)
  so the plate path is used. `repMax` only feeds the "about N reps" text.
- `buildPrescriptionCallout` defaults `repMax` to 12 so existing 4-argument callers/tests compile; the ViewModel always passes the real value.
- The `Use` button stays after it is tapped (tapping again re-fills the not-done rows with the same numbers).
- A swapped-in or added exercise gets a suggestion the same way (its own related history, never the old exercise's weight).

## prescription-accuracy (as the spec asks to state)
A first-time exercise keeps `prescribedKg/Reps = null`, also after "Use": it is the user's choice, not a prescription, and mixing estimates
into the accuracy card would blur it. Covered by a ViewModel test and by the instrumented test (a logged set has null prescribed values).
Storing the estimate separately is future work.

## Not verified
- Owner emulator checklist (AutoFit_Fresh) was not run; nothing was installed on any emulator.
- `StartingWeightFlowTest` is built but not run. Things that may need a tweak on the first run: text matching (`"Use"` is matched exactly and
  scrolled to; the card text by substring), and the logged-set check reads the Room table directly after a tick.
- Real data (Pixel_8, imported Strong sessions): suggestions are expected on new exercises there, but the real database was never read, so how
  many exercises would get one is unknown.
- Demo mode: covered by a ViewModel test (suggestion shown, nothing prefilled). No Compose UI test of the card on its own.

## Run the instrumented test (AutoFit_Fresh only; never the emulator with owner data; add `-s <serial>` if several devices are attached; never a Gradle `connected*` task)
```
.\gradlew.bat assembleDebug assembleDebugAndroidTest
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
adb shell am instrument -w -e class com.autofit.ui.StartingWeightFlowTest com.autofit.test/androidx.test.runner.AndroidJUnitRunner
```
