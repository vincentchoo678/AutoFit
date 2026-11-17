# set-weight-fill report

## Changes
- `WorkoutRowOps.kt`: `ghostWeightFor(rows, setNumber)` and `ghostSourceFor` (the same rule, returning the source row so the screen can
  say "from set N"). Null if the row is done, has its own weight, or nothing above has one; else the nearest earlier non-blank weight
  (ticked or not).
- `WorkoutViewModel.onToggleSet`: a weighted row with blank weight and a ghost uses the ghost text for `parseSetInput` and stores it
  in the row on tick. Validation, rest timer, `logSet`, warm-ups and the carry-forward are untouched. Bodyweight never takes a ghost.
- `WorkoutScreen.kt`: `CompactField` takes optional `ghost` / `ghostDescription` (grey `TextDisabled` text while blank, TalkBack
  "Weight, 12 kilograms, from set 1"); only the weight cell of `SetRow` passes them. No ghost in edit mode, bodyweight, cardio, warm-ups.
- Tests: new `GhostWeightTest` (8) and 4 ViewModel tests in `WorkoutViewModelTest`. No existing test asserted changed behaviour.

## Verify (real output)
`.\gradlew.bat assembleDebug testDebugUnitTest`: compiles; final run output below the table in the chat summary. Before the last
small test-comment cleanup: `1225 tests completed, 2 failed`; the 2 failures are the known, unrelated progression-fix ones
(`BodyweightOverloadTest.bodyweightWithAddedLoad_usesTheWeightedPath`, `LoadableWeightTest.nonBarbell_isUnchanged_andKeeps1_25Rounding`),
still waiting on the owner's decision. All 12 new tests pass.

## Choices beyond the spec
- `ghostSourceFor` added so the TalkBack text can name the source set; `ghostWeightFor` stays the spec'd `String?` function.
- Ticking set 3 while set 2 is blank logs set 1's weight (nearest earlier non-blank), covered by a test.

## Not verified
- Grey rendering, contrast in dark/light, TalkBack wording and the section 4 checklist (emulator-5556): no emulator touched.
- The spec says to commit routine-editor-polish first; it and progression-fix are still uncommitted in the working tree.
