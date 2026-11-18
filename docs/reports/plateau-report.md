# Report: plateau (spec 8 of 9)

Not committed. No Room change, no AI change, no `data/ai/` change.

## Verify (real output)
- `.\gradlew.bat assembleDebug`: BUILD SUCCESSFUL (no `e:` lines).
- `.\gradlew.bat testDebugUnitTest`: BUILD SUCCESSFUL. Summed from the result XML after the follow-up: **1402 tests, 0 failures**
  (new: `PlateauTest` 18, 7 new in `WorkoutViewModelTest`, 1 extra assertion in `TodayFormatTest`). The first run, before the
  follow-up, was 1400.
- Probe (synthetic dates, real database never read): on a history of 5 synthetic exercises (2 stalled, 1 rising, 1 stalled but
  last trained 40 days ago, 1 with 4 sessions) the note shows on **2 of 5**. Imported sessions count because the read goes
  through `HistoryRepository.observeExerciseHistory`, which includes them. How many of the owner's real exercises would show it
  is NOT known.

## Follow-up (owner decisions, applied)
1. Demo mode now shows the plateau note: the `isDemo` skip in `WorkoutViewModel.plateauFor` is removed. Test
   `plateau_noteIsShownInDemoMode_andDoesNotChangeTheDemoPrescription` (Demo Green: note shown, weight and reps equal to a
   Demo run without history).
2. Today respects the snooze: `stalledExercise(workouts, now, today, snoozedOn)` skips exercises where `isPlateauSnoozed` is true.
   `TodayViewModel.build` is now `suspend` and reads the snoozes of the exercises in history from `PlateauSnoozeStore`
   (new optional constructor/Factory param, wired in `AutoFitNavHost`). Test
   `stalledExercise_skipsASnoozedExercise_untilTheSnoozeEnds` (day 27 hidden, day 28 back, all snoozed gives no line).
- Re-run: `assembleDebug` + `testDebugUnitTest` BUILD SUCCESSFUL, **1402 tests, 0 failures** (`PlateauTest` 18, `WorkoutViewModelTest` 52).
- Not covered by a test: `TodayViewModel` reading the snooze store end to end (the domain rule is tested; the store read is a thin loop).

## Instrumented end-to-end test (built, NOT run)
`app/src/androidTest/java/com/autofit/ui/PlateauFlowTest.kt`, no production code changed.
- Real in-memory Room + real repositories + the real `WorkoutScreen`. Faked: the swap AI (a counting `SwapAiService`, no network),
  Health Connect (empty snapshot), the rest vibrator. Settings and snooze use TEST-ONLY SharedPreferences files
  (`plateau_flow_test_*`), deleted before and after each test, so the app's own prefs are never touched.
- Seed: 6 completed Barbell Bench Press sessions via `completeWorkoutBetween`, 12/10/8/6/4/2 days ago, scores 80, 85, 85, 85, 85, 85
  (one rep per session, so e1RM = weight; earlier best 85 vs recent best 85 = 0 %, a plateau). Control: the same seed with the
  6th at 87.5 (+2.94 % over 85, no note). Two extra chest exercises give the swap candidates.
  The first version of this seed (80, 82.5, 85 x4) was wrong: the last four beat the earlier best of 82.5 by 3.0 %, which is
  progress, so the test would have failed. Fixed after review.
- Tests: (1) note shows, "Swap exercise" opens the sheet (waits for "Suggested by AI", asserts exactly one fake AI call);
  (2) "Not now" hides the note, the snooze store marks bench, a fresh ViewModel + screen (the "relaunch") shows no note, and
  `stalledExercise(...)` is null with the stored snooze and non-null without it; (3) control, 6th session at 87.5: no note and
  `stalledExercise` is null.
- Build check: `.\gradlew.bat assembleDebug assembleDebugAndroidTest` compiled with no errors; `app-debug-androidTest.apk` was produced.
  `testDebugUnitTest` re-run: 1402 tests, 0 failures. The new test has NOT been executed on any device or emulator.
- Run it (AutoFit_Fresh only, never the emulator with owner data; add `-s <serial>` to adb if more than one device is connected;
  never a Gradle `connected*` task):
  ```
  .\gradlew.bat assembleDebug assembleDebugAndroidTest
  adb install -r app\build\outputs\apk\debug\app-debug.apk
  adb install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
  adb shell am instrument -w -e class com.autofit.ui.PlateauFlowTest com.autofit.test/androidx.test.runner.AndroidJUnitRunner
  ```
- Things that may need a tweak on first run (unverified): the "relaunch" swaps the ViewModel inside one `setContent`
  (a Compose rule allows `setContent` only once per test), so it proves persistence through the store, not a process restart;
  the Today check calls the domain `stalledExercise` with the stored snooze, it does not drive `TodayViewModel`; the sheet is
  detected by the "Suggested by AI" text, and note/buttons are found by text with `performScrollTo`.

## Changes
- `AutoFitConstants`: `PLATEAU_SESSIONS`, `PLATEAU_MIN_HISTORY`, `PLATEAU_MIN_GAIN_PERCENT`, `PLATEAU_LOOKBACK_DAYS`, `PLATEAU_SNOOZE_DAYS`.
- New `domain/history/Plateau.kt`: `Plateau`, `detectPlateau(scores)`, `detectExercisePlateau(sessions, now)` (best `setScore` per
  session, unscored/cardio skipped, 120-day look-back, no plateau if last session > `LAYOFF_HOLD_DAYS` ago), `isPlateauSnoozed`.
- New `domain/workout/PlateauSnoozeStore.kt` + `data/settings/SharedPreferencesPlateauSnoozeStore.kt`; wired in `AutoFitApplication`.
- `Dashboard.kt`: `Insight.Stalled`, `StalledExercise`, `stalledExercise(workouts, now, today, snoozedOn)` (skips snoozed
  exercises), `buildInsights(..., stalled = null)`.
  Order: deload, weekly goal, best improver, **stalled**, streak, gap; still `.take(2)`.
- `TodayViewModel` / `TodayFormat`: passes the stalled exercise (reads the snoozes from `PlateauSnoozeStore`); text "Bench Press has
  stalled for 4 sessions".
- `WorkoutViewModel`: `plateau` on `ActiveExerciseUiState`, `showPlateauNote` (only before the first tick and never with a set-adjust
  prompt), `plateauFor` (also in Demo mode), `onSnoozePlateau`. `WorkoutScreen`: `PlateauNote` (Swap exercise / Not now, 48 dp). `AutoFitNavHost` wiring.
- Tests: `PlateauTest`, `WorkoutViewModelTest` plateau block, `TodayFormatTest`; `Fakes.kt` gets `FakePlateauHistory`, `FakePlateauSnoozeStore`.

## Choices beyond or different from the spec/plan
- History source for the Workout screen is `HistoryRepository.observeExerciseHistory(id).first()` (new optional constructor param),
  NOT a new `WorkoutRepository` method as the plan said: it already exists, includes imported sessions, and avoids a new Room query.
- Snooze is a small SharedPreferences store (no per-key map exists in the settings repository). Today respects it (owner decision,
  see Follow-up): a snoozed exercise gets no stalled insight until the 28 days end. For the owner checklist this means item 3
  (Today shows the stalled insight once) must be checked BEFORE tapping "Not now" in item 2, or on a second stalled exercise.
- Today picks the exercise with the most flat sessions across all history (ties: most recently trained), not only the current routine.
- The note re-appears if all ticks of an exercise are unticked (it is derived from "no set ticked").
- Simplified mode uses the same wording. Demo mode: the note IS shown (owner decision, see Follow-up): it reads real history and
  changes no weight, unlike the long-break lookup, which Demo skips.

## Limitation (red/deload sessions are not excluded)
Example: a lifter logs 100 kg for three sessions, then a Red/deload session at 85 kg, then 100 kg again. Best-of-four still reads
100 kg, so a stall is reported even though one session was deliberately light. Conversely a deload as one of the four never hides a
real stall. No readiness join was added, as the spec says.

## Not verified
- Owner emulator checklist (AutoFit_Fresh) was not run; nothing was installed on an emulator.
- The Compose `PlateauNote` has no JVM/UI test; it is only covered by the instrumented `PlateauFlowTest`, which is built but not run.
  Demo mode showing the note is covered by a JVM ViewModel test.
- The probe uses synthetic data only.
