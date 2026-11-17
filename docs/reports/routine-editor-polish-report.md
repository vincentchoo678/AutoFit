# routine-editor-polish report

## Changes
- `RoutineEditorViewModel.kt`: `EditorMode { NEW, EDIT, HISTORY }` replaces the stored `isFromHistory` flag (kept as a derived
  property); pure helpers `editorTitle`, `showGentleReminders`, `selectionAfterDayMove`; new `moveDay(from, to)` (`moveSelectedDay`
  now delegates to it).
- `RoutineEditorScreen.kt`: title per mode; reminders hidden in NEW and for an empty draft; the two text rows are gone; day chips are a
  `ReorderableChipRow`; MoreVert menu (Rename, Move left, Move right, Delete in red) next to "+", content description
  "Options for <day name>", hidden with no days.
- `common/ReorderableList.kt`: new `ReorderableChipRow` and pure `horizontalDragTarget` (the vertical `HoldToReorderHost` is untouched).
- `ExercisePicker.kt`: other-equipment switch defaults ON, chip order All, Cardio, Chest, ..., typing into an empty search sets "All".
- `RoutineHomePresentation.kt`: `exerciseDetailLine` drops equipment equal to the muscle group.
- New `RoutineEditorPolishTest.kt` (10 tests). No existing test asserted any changed behaviour.

## Verify (real output)
`.\gradlew.bat assembleDebug testDebugUnitTest`: build compiles; `1213 tests completed, 2 failed`. The 2 failures are NOT from this spec:
`BodyweightOverloadTest.bodyweightWithAddedLoad_usesTheWeightedPath` and `LoadableWeightTest.nonBarbell_isUnchanged_andKeeps1_25Rounding`.
They come from the uncommitted progression-fix work still in the tree (they assert the old behaviour and await the owner's decision).
All 10 new tests pass.

## Choices beyond the spec
- Tests are on pure functions (no ViewModel fakes needed): `selectionAfterDayMove` also shifts the selection when a different day is
  dragged across it, which the spec did not spell out.
- `press.consume()` after the long-press so releasing a held chip does not also select it.
- Mode is derived inside the ViewModel (`loaded` / `initialDraft`), so no navigation change was needed.

## Not verified
- Drag feel (pick-up, sliding neighbours, drop, scroll still works when idle), haptics, the dropdown and dark/light/font-scale 1.3 on a device:
  no emulator was touched. Owner checklist (spec section 3, emulator-5556) is still to run.
- The spec says to commit the previous spec first; progression-fix is uncommitted, so both sets of changes are in the working tree.
