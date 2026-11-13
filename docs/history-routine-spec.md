# history-routine spec ("Build from my history" + imported history reaches the AI)

**No schema change, no new dependency.** CLAUDE.md applies in full (hybrid boundary: part A is LOCAL only, no AI; part B changes the
routine payload only within the token-pruning rule). Model strings untouched, `local.properties` never read.

## Why
A user who imports Strong history already has a routine (the owner's last 12 workouts alternate "Upper" / "Lower"). Today:
(1) nothing turns that history into a routine; (2) the AI never sees it: `WorkoutWithPerformances.toSummary` drops every set with
`rirAchieved == null`, and imported sets (and beginner sets with no Easy / Good / Hard tap) have no RIR, so those workouts reach the
payload with no exercises at all.

## A. "From my history" (local, no AI)
1. **Entry:** the New routine sheet gets a third option "From my history" (under Generate with AI / Build my own), shown only when at least
   one completed workout finished in the last `HISTORY_ROUTINE_WINDOW_DAYS` (56, constant).
2. **Data:** new `WorkoutRepository.getCompletedSessionsSince(sinceMillis)` returning completed workouts (AutoFit and imported) with their
   sets, including cardio rows. Comment it `LOCAL UI ONLY: never used for AI payloads` (CLAUDE.md rule 1: the only AI history read stays
   `getRecentCompletedWorkouts(limit = 2)`). The window bounds it.
3. **Pick screen** "Build from your history": the distinct workout names (`routineDayName`, grouped case-insensitively, trimmed) of those
   sessions, each with "<n> times, last <day month>", sorted by count, then most recent. Checkboxes; the tick order becomes the day order
   (show a small 1, 2, 3 badge). 2 to 6 names (`ROUTINE_MIN_DAYS`..`ROUTINE_MAX_DAYS` or the existing day limits). Button
   "Build routine (<n> days)". Generic names such as "Afternoon Workout" are listed like any other.
4. **Pure `buildRoutineFromHistory(sessions, pickedNames, infoByName)`** (`domain/routine/`), per picked name from its MOST RECENT session:
   - Exercises in logged order, each once (repeats merged). Strength: sets = working-set count clamped to the hard limits (1..5);
     rep range from the logged reps (low = min, high = max), then fitted to the hard rules: clamp to 3..30; width < 2 -> high = low + 2;
     width > 6 -> centred on the median (low = max(3, median - 3), high = low + 6); target RIR = mean of the non-null RIR values rounded to
     0.5 and clamped 0..4, else 2.0. Cardio: minutes = duration rounded, clamped 5..60, the logged effort or EASY; only the first cardio
     item of the day. At most 8 items (the first 8). Custom exercises are allowed (this is a local routine).
   - No weights (routines never store weights); the first workout of the new routine prescribes from the same history as always, so
     progression simply continues from the imported numbers.
   - Name: the picked names joined with " / " + " (from history)", trimmed to 40 (e.g. "Upper / Lower (from history)").
5. **Review, then save:** the result opens in the existing routine editor as an UNSAVED draft (title "Review your routine"). Save runs the
   usual structure checks (a day with fewer than 3 items, a cardio-only day, etc. show the editor's normal messages). On save: source
   CUSTOM ("Your routine"), then the existing "Make active?" dialog. Back without saving discards the draft (existing "Discard changes?").

## B. Imported and untapped sets reach the AI (payload change within the rule)
- `toSummary` keeps strength sets with `rirAchieved == null` (cardio rows stay excluded). `LoggedSetSummary.rirAchieved` becomes nullable.
- `CompressedExerciseDto.avgRir: Float? = null`: the mean of the non-null values, or null (omitted from the JSON) when none.
- Custom-name filtering, the two-workout limit and every other rule are unchanged. `ROUTINE_PROMPT_VERSION` stays 3 (the prompt text
  already says recent workouts are for continuity only); note the payload change in the report.
- `NfrTokenBudgetTest` must still pass (under 350).

## Tests (JVM)
- `buildRoutineFromHistory`: order and merge; sets clamp; each rep-range fitting rule (width 0, 1, 7+, out of 3..30); RIR mean and default;
  cardio minutes clamp and one per day; 9 items -> 8; name trimming; result passes `validateRoutineStructure` (expectedDays = null) for a
  normal case.
- Pick list: grouping (case, spaces), counts, sort order, window boundary.
- Payload: an imported workout (no RIR) now appears with its exercises and no `avgRir` key; a mixed workout averages only the non-null RIR;
  custom names still never appear; cardio still excluded.
- Update existing tests that asserted the old drop-null-RIR behaviour; list them in the report with the reason (no weakening otherwise).
- Instrumented `SmokeTest`: the pick screen shows names with counts and the button text follows the number of ticks.

## Verification and report
`assembleDebug`, `testDebugUnitTest`, `assembleDebugAndroidTest`; instrumented via `adb install -r` + `am instrument` (NEVER a Gradle
`connected*` task). Report `docs/reports/history-routine-report.md`. Do not commit.

## Owner emulator checklist
1. Routines -> New routine -> From my history: "Upper" and "Lower" near the top with their counts.
2. Tick Upper, then Lower -> Build: the editor opens with "Upper / Lower (from history)", 2 days, your usual exercises and rep ranges.
3. Save -> Make active -> start Upper: targets come from your imported weights (not blank).
4. Generate with AI (debug logcat open): the request now carries your last two imported workouts' exercises (visible in the routine the AI
   keeps; input tokens rise only slightly).
