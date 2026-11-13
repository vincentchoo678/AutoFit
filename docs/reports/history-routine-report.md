# Report: history-routine (13 Nov 2026)

No schema change, no new dependency, model strings and `local.properties` untouched. Not committed.
Part A is local only (no AI). Part B changes the routine payload within the token-pruning rule.

## Part A: "From my history"
- **Constants** (`AutoFitConstants`): `HISTORY_ROUTINE_WINDOW_DAYS = 56`, `HISTORY_ROUTINE_MIN_DAYS = 2`, `HISTORY_ROUTINE_MAX_DAYS = 6` (no existing constant fits 2..6; `BUILDER_MAX_DAYS` is 7).
- **Data**: `WorkoutRepository.getCompletedSessionsSince(sinceMillis)` returning `HistorySession` / `HistorySet` (new `domain/model/HistorySession.kt`), commented `LOCAL UI ONLY: never used for AI payloads`. New `WorkoutLogDao.getCompletedSince` (same comment), mapper `toHistorySession` (rows sorted by timestamp then set number, cardio rows keep duration / distance / effort). The only AI history read is still `getRecentCompletedWorkouts(limit = 2)`.
- **Pure domain** (`domain/routine/HistoryRoutine.kt`): `historyWindowStartMillis`, `buildHistoryPickList` (grouped case-insensitively, trimmed and inner spaces collapsed; shown spelling = newest session's; sorted by count then most recent) and `buildRoutineFromHistory` implementing the spec's rules: logged order with repeats merged; sets clamped 1..5; rep range from min / max, clamped 3..30, width < 2 -> low + 2, width > 6 -> centred on the median; RIR = mean of non-null rounded to 0.5, clamped 0..4, default 2.0; cardio minutes `(sec + 30) / 60` clamped 5..60, logged effort or EASY, only the first cardio item per day; first 8 items; no weights; name = picked names joined " / " + " (from history)", trimmed to 40.
- **UI**: "From my history" in the New routine sheet, shown only when a workout finished in the window (`RoutineUiState.hasRecentHistory`, computed from the existing history flow). New pick screen (`HistoryRoutinePickScreen.kt`: checkboxes, "<n> times, last <d MMM>", 1 / 2 / 3 order badges, other boxes disabled at 6, button "Build routine (<n> days)" enabled for 2..6). The result opens in the existing routine editor as an unsaved draft titled "Review your routine"; it counts as dirty (existing "Discard changes?"), Save uses the usual structure checks, source CUSTOM, then the existing "Make active?" dialog.

## Part B: payload
- `toSummary` keeps strength sets with `rirAchieved == null` (cardio rows are still excluded); `LoggedSetSummary.rirAchieved` is `Float?` and the old `?: 0f` is gone, so an unrated set is never counted as RIR 0.
- `CompressedExerciseDto.avgRir: Float? = null`: mean of the non-null values, or null, which the client's `Json` (`encodeDefaults = false`) leaves out of the request. Custom-name filter, two-workout limit and everything else are unchanged. `ROUTINE_PROMPT_VERSION` stays 3.
- **Payload change in plain words:** an imported (or untapped beginner) workout used to reach the AI with no exercises; now it carries its exercise names, top weight, rep range and set count, with no `avgRir`. `NfrTokenBudgetTest` (< 350 tokens) still passes.

## Tests
- New JVM: `HistoryRoutineTest` (order and merge, most recent session, sets clamp, rep-range rules for width 0 / 1 / 2..6 / 7+ / below 3 / above 30, RIR mean / default / clamp, cardio minutes / effort / one per day, 9 -> 8 items, skipped unknown exercises, name trimming, a normal result passes `validateRoutineStructure(expectedDays = null)`, pick-list grouping / counts / sort / blank names, window start); `RoutinePayloadHistoryTest` (imported workout appears with no `avgRir` key in the encoded JSON, mixed workout averages only non-null, custom names and cardio still excluded, two-workout limit).
- New instrumented `SmokeTest`: pick screen lists names with counts, the button text follows the ticks (0, 1 day disabled; 2 days enabled with 1 / 2 badges), the New routine sheet shows "From my history" only when offered.
- **Existing tests changed because they asserted the old drop-null-RIR behaviour** (the spec expects this):
  - `ImportedWorkoutMappersTest.aiPayloadSummary_leavesOutSetsWithoutRir` -> `..._keepsSetsWithoutRir_withTheRirLeftNull` (both sets kept, null stays null).
  - `BeginnerEffortMappersTest.aiPayloadPath_dropsSetsWithoutRir_...` -> `..._keepsSetsWithoutRir_withTheRirNull_soNoTapIsNeverCountedAsZero` (set 1 kept with null RIR, set 2 keeps 2.0).
  - Five test fakes of `WorkoutRepository` got an `emptyList()` override of the new method (no assertion changed).

## Verification (real output, filtered)
- `assembleDebug`, `testDebugUnitTest`, `assembleDebugAndroidTest`: BUILD SUCCESSFUL.
- Unit tests: 1,089 (1,060 before), 0 failures, 0 errors, 0 skipped.
- Instrumented on emulator-5554 (`adb install -r` + `am instrument`, no `connected*`): OK (104 tests; 98 before).

## Choices beyond / different from the spec
- Exercises that are not in the library (e.g. an old "Unknown Exercise" row) are skipped; a routine item has to be a library exercise.
- A tied tick order is the tick order; unticking removes a name and the badges renumber.
- In both save and discard the editor returns straight to the Routine tab (the pick screen is skipped), so a discarded draft is gone.
- The draft is handed to the editor through a `remember`ed value in the nav host (same pattern as the pending workout); after process death the editor would open blank.
- A stray sed mistake briefly inserted a literal `$add` line into five test files; I noticed it when reading one of the files, removed all five lines, and compiled the tests only after that.

## Not verified
- **The flow on the emulator.** After the 104-test instrumented run the emulator degraded (the run took 491 s against about 300 s earlier, the app window rendered black, every frame janky, taps ignored; the Settings app rendered normally). Restarting SystemUI and the app did not help and I did not reboot the owner's emulator. So the owner checklist (New routine -> From my history, tick Upper then Lower, "Review your routine" with 2 days, save -> make active -> start Upper, targets from imported weights) was NOT driven. What covers it: the pure builder tests, the pick-screen and sheet SmokeTests, and a clean build. The navigation wiring (pick -> editor draft -> back to the Routine tab) has no automated test (no NavHost harness).
- The AI request on a live call (checklist item 4) was not run (needs a real API call).
- I did not check whether the black rendering is caused by this change; evidence against it: the same APK passed all 104 instrumented tests and the UI tree (uiautomator) was intact, but it is not proven.

## Pick screen polish (13 Nov 2026, `history-pick-polish-spec.md`)

Looks only: no logic, schema, AI or dependency change. File: `HistoryRoutinePickScreen.kt`.

**Changes**
- **One title.** The screen is now back arrow + "Build from your history" (the old "Routine" app-bar title and the large header title are gone); the explanation sits under it as body text: "Pick the workouts to turn into days, in the order you train them." The visible layout is a new stateless `HistoryRoutinePickScreenContent` (the screen only wires the ViewModel), so the SmokeTest can check the real title.
- **Cards.** Each workout is a full-width card (Fill, 14 dp radius like `AppCard` / `ChoiceCard`, 16 dp inner padding, 8 dp between cards), the whole card selectable (the checkbox is gone). Name (titleMedium) and "14 times · last 9 Nov" (labelMedium, secondary colour) on the left; on the right an always-visible 28 dp circle: empty outlined when not ticked, a numbered `Done` / `OnDone` badge when ticked, and a ticked card also has a 1.5 dp `Done` outline. At 6 ticked the unticked cards are dimmed (alpha 0.45) and ignore taps, as before.
- **Hint** under the list (scrolls with it): "Days follow the order you tick. You can rename and reorder them in the editor next."
- **Pinned button**: disabled "Pick at least 2 workouts" for 0 or 1 ticks, otherwise "Build routine (<n> days)". The 2..6 rule is unchanged.
- **TalkBack**: each card is merged and reads "<name>, <n> times, last <date>" with the state "selected, day <k>" / "not selected".

**Choice different from the spec:** the empty circle uses the `Outline` colour, not `Divider`. `Divider` is almost the same colour as the card's Fill in both themes (dark 242424 on 1A1A1A, light EFEFEF on F4F4F4), so the empty circle would not be visible, which was one of the complaints.

**Tests** (`SmokeTest`, instrumented): the names and "n times · last d MMM" text; one title ("Build from your history" appears once, "Routine" does not appear); the hint; "Pick at least 2 workouts" disabled at 0 and at 1 tick; with a real tick list, tapping the Upper and Lower cards gives badges 1 and 2, the state descriptions "selected, day 1" / "selected, day 2", and "Build routine (2 days)"; untapping Upper makes Lower day 1 (no "2" left, Upper "not selected", the button back to "Pick at least 2 workouts"); two ticks given up front show badges 1 and 2. The old checkbox-era button-text tests were replaced by these (the spec asked for it).

**Verification:** `assembleDebug`, `testDebugUnitTest` (1,120 tests, 0 failures, unchanged: no logic changed), `assembleDebugAndroidTest`: BUILD SUCCESSFUL; instrumented via `adb install -r` + `am instrument` (no `connected*`): OK (115 tests; 112 before, +3 new pick tests net).
- **Dark, real app, emulator:** New routine -> From my history shows the cards with spacing, one title, the hint and "Pick at least 2 workouts"; tapping Upper then Lower gives badges 1 and 2 with green outlines and "Build routine (2 days)"; untapping Upper turns Lower into 1 and the button back to "Pick at least 2 workouts" (screenshots). I backed out with the system Back (nothing was built or saved).
- **Light:** I did not change the owner's theme setting. A temporary instrumented test (deleted afterwards, and its PNGs removed from the device) rendered the same screen in light: empty circles, spacing and text are fine. Its dark render had a light page and black card text only because that test harness has no `Surface`; the real-app dark screenshot above is the dark verification. The light check is therefore a harness render, not the real app in light mode.

**Not verified:** TalkBack itself (only the semantics values are asserted); rotation; the "6 ticked" dimming on a device (it needs 6 distinct workout names; the emulator has 5; the rule is unchanged code).
