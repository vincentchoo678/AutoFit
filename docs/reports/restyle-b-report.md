# restyle-b report

Status: implemented, not committed, not run on a device or emulator.

## Verification (real output)
- `.\gradlew.bat assembleDebug --console=plain` -> `BUILD SUCCESSFUL`.
- `.\gradlew.bat testDebugUnitTest --console=plain` -> `BUILD SUCCESSFUL`.
- Tests, counted from `app/build/test-results/testDebugUnitTest/*.xml`: **224 run, 0 failures, 0 errors**.
  - Before: 208 (after restyle-a). After: 224.
  - New: 11 in `PrescriptionCalloutTest`, 5 in `RoutineHomePresentationTest`.
  - No existing test was changed.
- `git diff` on `domain/` and `data/`: empty. Nothing outside `presentation/` changed.

## Files
**New**
- `presentation/common/ui/Sheet.kt` (`AutoFitSheet`: white, 24 dp top corners, 32x4 handle, Ink 40% scrim)
- `presentation/routine/RoutineHomePresentation.kt` (pure text helpers)
- `presentation/workout/PrescriptionCallout.kt` (pure callout, readiness-line, progress and target-summary builders)
- Tests: `PrescriptionCalloutTest`, `RoutineHomePresentationTest`

**Changed**
- `RoutineSelectionScreen.kt` (Routine home plus preview sheet)
- `RoutineEditorScreen.kt`, `ExercisePicker.kt`
- `WorkoutScreen.kt`, `SwapSheet.kt`
- `ReorderableList.kt` (reorder overlay rows)
- `RoutineViewModel.kt`, `WorkoutViewModel.kt` (presentation-only UiState fields)

**Parameters added to the restyle-a components** (no second versions created)
- `AppCard(onClick)`: darkens Fill slightly while pressed, no coloured ripple.
- `TextAction(color)`
- `StepperButton(container)`

## UiState fields added (all presentation-only)
- `RoutineUiState.exerciseInfo: Map<String, MasterExercise>`
  - Source: `masterExerciseRepository.getAll()`, loaded in the `RoutineViewModel` init.
  - Used for the "<Muscle group>, <equipment>" lines in the preview sheet.
- `ActiveExerciseUiState.prescription: PrescriptionInfo?`
  - It copies `actionType`, `percentChange` and `recommendedWeightKg` from the existing `OverloadRecommendation`, and `lastWeightKg` from the existing `PerformanceLog`.
  - Set in `resolvePrescription`. No recalculation anywhere.
- `ActiveExerciseUiState.origin: ExerciseOrigin` (PLANNED / SWAPPED / ADDED)
  - Set to SWAPPED on swap confirm and ADDED in `addExercises`.
  - Drives the "Swapped in" and "Added" chips.
- Nothing was needed for the swap sheet. `SwapSheetState.Suggestion.fromCache` already separates the "Saved suggestion" and "Suggested by AI" pills.

## Choices beyond the spec
- **Routine home overline.** It always reads "Your routine". A saved routine carries no AI-versus-custom marker, and adding one needs a `data`/`domain` change, so "Built for you" is not shown.
- **Workout exercise block.** It is a white block with a 1 dp Divider border, not a Fill `AppCard`. The set inputs are Fill boxes and would vanish on a Fill card.
- **Callout colour.** It follows today's readiness flag; a Deload prescription is always Red.
- **Callout second line.** It is the existing rationale text from the prescription result, not a new short phrase.
- **Readiness line.** The text is "Green, increase load", "Yellow, hold loads" or "Red, reduce load". The Red line never says "deload", because the consecutive-red count is not in workout state.
- **Bodyweight callout.** It shows when the exercise is bodyweight and either it is the first time or the last logged weight was 0.
- **Tick states.**
  - "Next" is the first unticked set of that exercise.
  - The tick is a 40 dp touch target around the 24 dp circle.
  - Ticked inputs stay non-editable, as before.
- **Set-row swipe background.** It is Fatigued with a white "Delete" label, radius 8, to match the compact row. The editor card swipe uses radius 14 as specced.
- **Reorder overlay.**
  - Held row: Fill with a 4 dp shadow. Other rows: white with a Divider border, radius 14.
  - The spec's "Add exercises" and "Cancel workout" at the bottom of reorder mode are not in the overlay. It is a full-cover gesture layer, and adding buttons there risks the drag handling.
  - Those two buttons remain at the bottom of the underlying list.
- **Swap sheet.** The "Your pick" pill and the chosen name appear above the buttons once a row is selected, in both the candidate-list and failed states.
- **Editor.**
  - Save moved from the top bar to a bottom `PrimaryButton`.
  - The day selector is a horizontally scrolling `ChoiceChip` row.
  - Validation issues are a plain Fatigued list at the top (the red box is gone).
  - The issues are not tied to individual items, because the validator output has no item key in the UI.
  - Added `+` stays beside the chips.
- **Routine-home dialogs.** They are now `rememberSaveable` and use the theme.
- **Rest dialog.** Its inner buttons stay Material `OutlinedButton`s; only its container and Done button are themed.

## Mockup elements skipped or approximated
- Reorder-mode bottom buttons inside the overlay (above).
- "Built for you" overline (above).
- Exact mockup pixel layouts: I used the spec's numbers and the restyle-a tokens, and did not compare against the SVGs.

## Preserved behaviour (by construction, not by a device run)
All of these are still in the code:
- **Gestures:**
  - swipe-delete of a set (disabled for the last set);
  - swipe on a rest divider to "Remove rest", which snaps back and shows "No rest";
  - long-press reorder via `reorderHeader` and `HoldToReorderHost`, untouched except for the row visuals.
- **Workout flows:**
  - Add exercises picker;
  - Cancel workout opens the Discard dialog;
  - back-press opens the Discard dialog;
  - the finish confirmations (unticked count, empty-session discard);
  - rest timer with -15/+15/Skip;
  - per-set rest dialog (adjust, No rest, Apply to all);
  - add set with default rest.
- **Routine home:** the grid, preview sheet, Last done, the "..." menu, and the Build-new and Regenerate dialogs.
- **Swap sheet:** all five states (Loading, Suggestion, Failed, CandidateList, NoCandidates) and the "untick to swap" menu rule.

## Could not verify
- The owner emulator checklist (section 10) has not been run: visuals, the ticking progress bar, gestures feel, the rest-timer countdown, swap flows (cache vs AI vs airplane mode), and rotation mid-session.
- The `@Preview` functions compile but were not rendered; there are no preview images. Names:
  - Routine home: `RoutineHomeAiPreview`, `RoutineHomeCustomPreview`, `RoutineHomeEmptyPreview`, `DayPreviewSheetPreview`.
  - Editor: `EditorCardPreview` (card only; the full editor screen is stateful).
  - Workout: `WorkoutMidSessionPreview` (ticked, next and later sets plus a running rest timer), `WorkoutFirstTimePreview`, `WorkoutBodyweightPreview`, `WorkoutRedDeloadPreview`, `ReorderModePreview`.
  - Swap sheet: `SwapSuggestionAiPreview`, `SwapSuggestionCachePreview`, `SwapLoadingPreview`, `SwapFailedPreview`, `SwapCandidateListPreview`, `SwapNoCandidatesPreview`.
- The routine-preview sheet and swap sheet rely on `ModalBottomSheet` custom handle and scrim parameters; they compile but I have not seen them on screen.

## RHR classifier (follow-up)
- `classifyRhrDeviation(Float): ReadinessLevel` is now a public pure function in `domain/workout/SessionSummary.kt`, next to `classifyRirDelta`. It reads `RHR_NORMAL_THRESHOLD_PERCENT` and `RHR_MODERATE_THRESHOLD_PERCENT` from `AutoFitConstants`: <= normal is GREEN, <= moderate is YELLOW, above is RED. Negative deviations are GREEN.
- `EvaluateReadinessUseCase.scoreFromRhrDeviation` now maps that result to the 0/1/2 score. The duplicated thresholds and the now-unused `AutoFitConstants` import are gone from the use case.
- `ReadinessScreen` imports the domain function. The presentation copy in `ReadinessPresentation.kt` is deleted.
- Behaviour is unchanged: no existing readiness test was edited, and all of them pass.
- Tests: the one presentation test that exercised the copy (`rhrClassificationFollowsConstants` in `ReadinessPresentationTest`) was moved, not dropped. It is replaced by `ClassifyRhrDeviationTest`, 5 tests: exactly 3%, just above 3%, exactly 7%, just above 7%, negative.
- Results: `assembleDebug` BUILD SUCCESSFUL; `testDebugUnitTest` BUILD SUCCESSFUL. **228 tests, 0 failures, 0 errors** (224 before, minus 1 moved, plus 5 new). Not committed.
