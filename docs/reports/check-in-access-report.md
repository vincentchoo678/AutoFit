# Report: check-in-access

Spec: `docs/check-in-access-spec.md`. Nothing committed. No Room change, nothing in `data/ai/`.

## Changes
**Part 1: Today card chips (2.1)**
- `domain/readiness/CheckInStore.kt`: new pure `canEditCheckInToday(storePresent, isDemo, finishedToday)`.
- `ReadinessViewModel.assess()` now calls it (no behaviour change).
- `TodayViewModel`: optional `checkInStore` and `readinessRepository` (trailing params + Factory), `TodayUiState.canEditCheckIn` (set in `refresh()`, kept across the combine update), `onCheckIn(answer)`: ignored when not editable or when the answer is already the selected one; otherwise `store.set(today, answer)` then `refresh()`.
- `TodayScreen`: caption "How do you feel today?" + `CheckInChips` between the signals line and "See details"; `onCheckIn` wired through `TodayContent` (default `{}`, so previews compile).
- `CheckInChips` (`common/ui/CheckInSheet.kt`): now a `FlowRow` (wraps at large font) and each chip sets the `selected` semantic.
- `AutoFitNavHost`: passes `checkInStore` and `readinessRepository` to the Today factory.

**Part 2: Settings switch (2.2)**
- `AppSettings.askCheckIn = true`, `SettingsRepository.setAskCheckIn`, key `ask_check_in` in `SharedPreferencesSettingsRepository`.
- `SettingsScreen`: switch right after "Automatic warm-up sets", label and helper text exactly as in the spec.
- `WorkoutViewModel.init`: sheet condition gains `settingsRepository.current().askCheckIn`. When off, nothing is stored and the day is not marked asked.

**Part 3: tests (additions only)**
- New `CanEditCheckInTodayTest` (8 combinations), new `TodayCheckInTest` (5 tests: tap stores + re-assesses to Red with a different prescription headline, Demo, today's row exists, no store, repeat tap writes once).
- `WorkoutViewModelTest`: +3 (switch off: no sheet, day not marked asked, stored answer used; switch on: sheet still shows).
- `SettingsRepositoryTest`: +1 (default on, persists, observers see it).
- `Fakes.kt`: `FakeSettings.setAskCheckIn`; `FakeReadiness.rowToday` (default null, so `getAssessmentForDate` behaves as before).

## Verify (real output)
- `.\gradlew.bat assembleDebug testDebugUnitTest`: `BUILD SUCCESSFUL`.
- Result XML totals: 1337 tests, 0 failures, 0 errors (includes the new tests above).
- `assembleDebug` also built successfully after Part 1 and after Part 2.
- No existing test needed changing or removed.

## Choices beyond the spec
- `TodayViewModel` needed a `ReadinessRepository` to know "finished today" (the spec says to use the same rule but Today had no access to it). Added as an optional parameter; lookup failure counts as finished (chips hide), same as Readiness.
- Selected-chip announcement uses the `selected` semantic on each chip rather than a custom "Fresh, selected" string.
- The switch is read at the moment the workout starts (`settingsRepository.current()`), so a change in Settings applies to the next workout.

## Not verified
- Section 4 emulator checklist (not run; no emulator interaction).
- TalkBack wording and tap isolation: the chips sit inside the clickable card, which merges descendant semantics. The existing "See details" / "Connect heart rate" actions follow the same pattern, but I have not confirmed on a device that a chip tap never opens Readiness, nor how TalkBack reads the chips. If it misbehaves, move the chips row just below the card.
- Font scale 1.3 wrapping and light/dark appearance (FlowRow should wrap; chip height is a fixed 34 dp from `ChoiceChip`, so tall text may clip).
