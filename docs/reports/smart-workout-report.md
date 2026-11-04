## smart-workout report

Status: implemented, not committed, not run on a device or emulator.

## Needs your decision: one spec example is arithmetically inconsistent
The spec lists **W = 80 barbell -> 31.25x8, 47.5x5, 62.5x3**. By the spec's own rule ("fraction x W rounded DOWN to the rounding step", 1.25 kg), the last step is 0.8 x 80 = 64, and 64 / 1.25 = 51.2, so rounding down gives **63.75**, not 62.5. The other three examples (W=100, W=40, dumbbell W=30) and the first two steps of W=80 all match the stated rule exactly. I implemented the stated rule, so W=80 gives **31.25 x 8, 47.5 x 5, 63.75 x 3**, and the test asserts 63.75 (with a comment). The owner checklist item 1 ("31.25x8, 47.5x5, 62.5x3") will therefore show 63.75 on screen. If you really want 62.5 there, the rule would have to change (for example a 2.5 kg step for the 80% set), which would break the other examples, so I did not guess.

## Verification (real output)
- `.\gradlew.bat assembleDebug --console=plain` -> `BUILD SUCCESSFUL`.
- `.\gradlew.bat testDebugUnitTest --console=plain` -> `BUILD SUCCESSFUL`.
- Tests, counted from `app/build/test-results/testDebugUnitTest/*.xml`: **411 run, 0 failures, 0 errors**. Before: 379. After: 411 (32 new). No existing test was changed.
- Schema unchanged (version 8; no new schema file). No new dependency. `ClaudeAiClient.kt` and `local.properties` untouched. Nothing here goes near the AI.

## Plan answers
- **Compound/isolation field:** `MasterExercise.isCompound`.
- **Barbell:** the exercise's required equipment contains `BARBELL`.
- **Rounding helper:** the weight increment is `AutoFitConstants.DEFAULT_WEIGHT_INCREMENT_KG` (1.25). The existing round-to-increment lives privately in the overload use case and rounds to nearest, so I added a pure `roundDownToStep` (with a small epsilon so 0.6 x 80 does not lose a step to floating-point error).
- **Where session rows are built:** `WorkoutViewModel.buildStateFor` / `buildInitialRows`; warm-ups are planned after the rows exist.

## What was built
**Settings (new)**
- `AppSettings(autoWarmups = true, barWeightKg = 20.0, availablePlatesKg = [25, 20, 15, 10, 5, 2.5, 1.25])` and the `SettingsRepository` port in `domain/settings/`; `SharedPreferencesSettingsRepository` (data layer, no new dependency) keeps a StateFlow refreshed after each write.
- Profile hub row "Settings" opens a Settings screen: the "Automatic warm-up sets" switch with the spec's caption, "Bar weight" chips (20 / 15 / 10 kg) and "Plates you have" chips. `togglePlate` ignores removing the last plate (at least one stays), and the repository ignores an empty list.
- Settings are read when a workout starts, so a change applies to the NEXT workout (checklist item 4).

**Automatic warm-ups (`domain/workout/Warmups.kt`)**
- `planWarmups(candidates, autoWarmups, barKg, stepKg)` returns warm-ups per exercise in session order. An exercise gets them only if: the setting is on, it is compound and weighted (not bodyweight or rep-based), its working weight is at least 30 kg, and it is the first compound exercise for its muscle group in the session.
- Scheme from constants: (0.40, 8), (0.60, 5), (0.80, 3), rounded DOWN to 1.25 kg. Barbell: steps below the bar collapse into one "Empty bar x 10" step at the bar weight. Other equipment: steps under 5 kg are dropped. Steps equal to the previous one or reaching the working weight are dropped.
- **Warm-ups never count.** They live in `ActiveExerciseUiState.warmups`, apart from `rows`, and are never saved. There is no code path from a warm-up to `logSet`, so progression, volume, PRs, readiness, history and the AI cannot see them. The comment is at the data class and at `planWarmups`. The progress bar and set counts come from `countWorkingSets(...)` (rows only), and the Finish warning uses rows too.
- **Recompute rule:** when the first working set's weight is edited, or an exercise is added, swapped or reordered, the plan is recomputed, but only for exercises with no ticked working set (`recomputeWarmups`). An unchanged plan is left alone, which keeps the user's ticks and removed rows. Resume recomputes warm-ups fresh and does not restore warm-up ticks; a resumed lift that already has ticked sets gets none.
- **UI:** a "Warm-up (not counted)" caption, rows "W1, W2...", muted text on a lighter Fill box, Previous column blank, RIR shown as "-", a tick circle (session-only, no rest timer), and swipe-left to remove a row (Fatigued "Remove").

**Plate calculator (`domain/workout/PlateCalculator.kt`)**
- `platesPerSide(target, bar, plates) -> PlateResult(exact, perSide, loaded, nextUp, lighterThanBar)`; greedy over the sorted plates, repeats allowed, with a comment on why greedy is exact for standard denominations. `nextUp` = the closest lighter load plus one smallest plate on each side.
- Barbell exercises show a **"Plates"** action next to the name. The sheet shows "Plates for 84.0 kg", a +/- 2.5 kg stepper, "Bar 20 kg", "Each side: 25 + 5 + 2.5" with a drawn bar and mirrored Ink plates (height scales with weight). When the target cannot be made: "Closest you can load: 82.5 kg or 85 kg" with each side's plates for both. Below the bar: "Lighter than the bar". The empty bar reads "Empty bar".

## Deviations and gaps
- The W=80 example above (62.5 vs 63.75).
- **Long-press on a kg field to open the plate calculator is not implemented.** Text fields already use long-press for text selection, and the "Plates" action covers the feature; the sheet starts from the first set's weight.
- **Warm-up weight and reps are shown read-only**, in the lighter boxes, rather than as editable inputs: they come from the plan and are session-only. Removing a row is by swipe.
- **The "Empty bar" step has no special label** on its row; it simply shows the bar weight and 10 reps.
- **Spec test "saved performances: fake repo receives only working sets"** is covered structurally, not with a ViewModel test: `WorkoutViewModel` needs the Android main dispatcher, which these JVM tests do not have. The tests assert the counts and Finish outcome from rows only, that warm-ups are a separate list with no set numbers, and that `onToggleSet` (the only path to `logSet`) reads `rows`. A run on the emulator should confirm that History shows no warm-ups.
- With a 15 kg bar and W=40 the first step is 15 kg (not below the bar), so it stays a normal 15 x 8 step, not an "Empty bar".

## Tests added (32)
`WarmupsAndPlatesTest` (the spec's warm-up table, minimum working weight, isolation, bodyweight, setting off, first-time exercise, second compound for the same muscle, bar weight, recompute-vs-tick rule, all the `platesPerSide` examples, last-plate rule), `SettingsRepositoryTest` (defaults, round trip over the same fake prefs, empty list ignored, corrupt value falls back), `WarmupCountsAndPlateTextTest` (counts and Finish outcome ignore warm-ups, plate wording).

## Could not verify
The owner emulator checklist (section 6): the warm-up rows on a barbell bench, ticking them leaving the progress bar and summary volume unchanged, no warm-ups for a second chest lift or an isolation lift, the Settings changes (warm-ups off, bar 15 kg, removing the 1.25 plates) showing up in the next workout and the Plates sheet, and the 84 kg plates example. Screens and the plate drawing are unseen; previews compile but were not rendered.

## Follow-up: barbell warm-ups use loadable weights
- `planWarmups` takes the user's plates (`platesKg`, default `DEFAULT_PLATES_KG`); `WorkoutViewModel` passes `settings.availablePlatesKg`.
- Barbell steps: `fraction x W` goes through `platesPerSide(target, barKg, plates).loaded` (closest lighter loadable weight). A target below the bar is kept as is so it still collapses into the single "Empty bar x 10" step. Non-barbell exercises still use `roundDownToStep`. Duplicate and `>= W` dropping is unchanged.
- This supersedes the earlier 62.5 vs 63.75 deviation: W=80 now gives 30x8, 47.5x5, 62.5x3, matching the spec.
- Tests: W=80 -> 30/47.5/62.5; W=100 -> 40/60/80; W=40 -> 20x10 (empty bar), 22.5x5, 30x3 (24 -> 2 kg/side -> 1.25 -> 22.5; 32 -> 6 kg/side -> 5 -> 30); new plates {20,10,5} test, W=80 -> 30, 40, 60.
- `assembleDebug` and `testDebugUnitTest` succeeded. Not committed.
