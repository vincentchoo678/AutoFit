# Report: custom routine builder

Spec: `docs/routine-builder-spec.md`. Nothing committed. No Room change (version stays 5, `app/schemas` untouched). The Cloud AI is not called anywhere in this feature, and no AI-path guardrail was changed.

## Verify output (filtered)

`.\gradlew.bat assembleDebug --console=plain`
```
BUILD SUCCESSFUL in 1s
```
(Earlier builds in the same session: A 10s, B 9s after one fix, C 6s. The last run is fast because it was cached.)

`.\gradlew.bat testDebugUnitTest --console=plain`
```
BUILD SUCCESSFUL in 5s
```
Result XML: 113 tests, 0 failures, 0 errors, 0 skipped. 29 are new (`RoutineEditingTest`); the previous 84 pass unchanged.

During Part B the build failed once (`e:` lines in `RoutineEditorViewModel.kt`: a trailing lambda bound to the wrong parameter of a private helper). I split the helper into `edit` and `editSelecting`, and the build then passed.

## Files

Created
- `domain/routine/RoutineEditing.kt`
- `presentation/routine/RoutineEditorViewModel.kt`
- `presentation/routine/RoutineEditorScreen.kt`
- `presentation/routine/ExercisePicker.kt`
- `src/test/.../domain/routine/RoutineEditingTest.kt`
- `docs/reports/routine-builder-report.md`

Changed
- `domain/common/AutoFitConstants.kt`
- `presentation/routine/RoutineSelectionScreen.kt`
- `presentation/navigation/AutoFitNavHost.kt`

## Choices beyond the spec
- **Extra constants:** besides the spec's limits, I added `BUILDER_DEFAULT_SETS` and the compound/isolation rep and RIR defaults (6-10 @ 2.0, 10-15 @ 1.0) so no number is hard-coded.
- **Picker as an overlay:** it is a full-screen composable shown inside the editor screen, not its own route. Selections are lost if the picker is closed with back.
- **Duplicate checks:** `addExercises` and validation compare exercise names case-insensitively.
- **Duplicate-day reporting:** it flags the later day.
- **Names are trimmed before validating and saving:** so "Day 1" and " day 1 " collide.
- **Rep steppers keep low <= high:** raising low past high drags high up, and lowering high past low drags low down. This is an editor convenience on top of the validation rule.
- **Add exercises is disabled when a day reaches 12 exercises.**
- **Issues list:** it is cleared on any edit (stale), shows up to six items, and a failed Save jumps to the first issue's day tab.
- **Editor title:** it reads "Edit routine" in both new and edit modes.
- **Unrequested helper:** `RoutineIssue.message()` lives in the domain file as plain strings, which keeps it Android-free but puts UI wording in the domain layer.
- **Entry points:** Routine selection with no routine shows "Generate with AI" and "Build my own". With a routine it shows "Edit routine" beside "Regenerate". The Regenerate dialog is unchanged.

## Not verified
- None of the new screens was run on a device or emulator: the layout, the discard dialog and system back gesture, the picker, the tab highlight after a failed save, and the return to Routine selection after saving.
- I did not check that Routine selection re-renders after save. It should, because it observes `observeActiveRoutine()`, but I have not seen it happen.
- ViewModel logic (save, dirty tracking, edit-mode fallback to a blank draft) has no unit tests. Only the pure domain functions are tested, as the spec asked.
- `isDirty` compares the draft with the loaded original by value, so an edit that is later reverted by hand counts as clean.

## Known limitations (as per spec)
One active routine at a time, with no templates, copy-day or drag-to-reorder. The draft is not restored after process death. Regenerating with AI replaces a custom routine after the existing confirmation.
