# readiness-history report

## Changes
- `AutoFitConstants.READINESS_HISTORY_ROWS = 14`.
- `ReadinessPresentation.kt` (pure): `ReadinessHistoryRow`, `readinessHistoryRows(records, today, simplified, locale)`,
  `historyDateLabel`, `historyEffectText` (percentages from `SINGLE_RED_REDUCTION_PERCENT` / `DELOAD_REDUCTION_PERCENT`),
  `talkBackText()`, `NO_READINESS_HISTORY_TEXT`. Deload uses the existing `isDeload(level, streak)`.
- `ReadinessViewModel`: optional `readinessRepository` (default null, so the existing 2-argument test constructor still compiles);
  `history` in `ReadinessUiState`; collects `observeRecentHistory(14)`. Factory and `AutoFitNavHost` pass `application.readinessRepository`.
  Nothing is saved; demo values are never persisted so they cannot appear.
- `ReadinessScreen.kt`: `RecentReadinessSection` at the bottom of the loaded state (before the debug card): colour dot, date, level word,
  "Deload" pill, reason + effect on line two, one merged TalkBack description per row, or the empty-state sentence.
- Tests: new `ReadinessHistoryPresenterTest` (10). `FakeReadiness` in `testing/Fakes.kt` gained `history` / `lastHistoryLimit`
  (additive, existing behaviour unchanged).

## Verify (real output)
`.\gradlew.bat assembleDebug testDebugUnitTest`: compiles; `1235 tests completed, 2 failed`. The 2 failures are the known, unrelated
progression-fix ones (`BodyweightOverloadTest.bodyweightWithAddedLoad_usesTheWeightedPath`,
`LoadableWeightTest.nonBarbell_isUnchanged_andKeeps1_25Rounding`), still awaiting the owner's decision. All 10 new tests pass.
No existing test asserted changed behaviour.

## Choices beyond / against the spec
- Level words: the spec says "Fresh / Moderate / Fatigued exactly as the screen already names them", but the screen's existing words
  are "Fully recovered / Moderate fatigue / Fatigued" (`stateHeadline`). I used the existing words. One-line change if "Fresh" is wanted.
- The saved record's `reasoning` is a "Restored from history ... RIR" placeholder, so the reason is rebuilt from the stored numbers in the
  "Based on" wording. The private `reasonsFor` needs the baseline bpm, which is not stored per day, so "(60 bpm)" is left out.
- Only the first reason is shown: resting heart rate when recorded, else the last-session effort (RIR number, or the plain effort word in
  simplified mode, never "RIR").
- Dates use the device locale (`Locale.getDefault()`); tests pass `Locale.ENGLISH`.

## Not verified
- Layout at font scale 1.3, both themes, TalkBack, and the section 4 checklist (emulator-5554, read only; second emulator fresh install
  for the empty state): no emulator touched.
- The queue says to commit the previous spec first; progression-fix, routine-editor-polish and set-weight-fill are still uncommitted.
