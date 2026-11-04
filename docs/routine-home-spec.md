# Task: Routine "folder" home with day cards and preview sheet

Replace the day-tabs layout on the Routine selection screen with a routine "folder": one header for the active routine and a two-column grid of day cards.
Tapping a card opens a preview sheet with the full exercise list and a Start button. Starting a workout must use the EXISTING start path unchanged.

No Room schema change: do NOT bump the database version.

## Ground rules
- Follow CLAUDE.md. Smallest change that does the job; no unrelated refactors.
- Paths are LOGICAL package locations under `com.autofit`. Find existing files by name; match each file's own `package` line.
- Do NOT change model strings in ClaudeAiClient.kt. Do NOT read local.properties.
- Domain stays pure Kotlin. Tunable numbers go in `AutoFitConstants`.
- Plain Material 3 for now (visual restyle comes later).
- Existing behaviour stays: regenerate confirm dialog, profile-change dialog, Edit routine, Build my own, Generate with AI, workout start and readiness gating.
- Never weaken or delete existing tests.

## Verify (report real output; do not claim success without running)
1. `.\gradlew.bat assembleDebug --console=plain` : show ONLY lines starting with `e:`, containing `FAILED`, or the final BUILD line.
2. `.\gradlew.bat testDebugUnitTest --console=plain` : same filter.
3. Do not commit. Write your report to `docs/reports/routine-home-report.md`; print a five-line summary.

## Part A: domain helpers (pure Kotlin)
Create `domain/routine/RoutineHome.kt`:
- `formatRelativeDay(thenMillis: Long, nowMillis: Long, zone: java.time.ZoneId): String`. Compare LOCAL CALENDAR DATES, not 24 h spans:
  same date -> "Today"; 1 day -> "Yesterday"; 2..13 days -> "N days ago"; 14..59 days -> "N weeks ago" (days / 7, floored); 60+ days -> "N months ago" (days / 30, floored).
  If `thenMillis` is after `nowMillis` (clock skew) -> "Today".
- `summarizeExercises(names: List<String>, maxShown: Int = AutoFitConstants.ROUTINE_CARD_MAX_NAMES): String`:
  first `maxShown` names joined by ", ", then ", +N more" when there are extras; empty list -> "No exercises".
- Add to `AutoFitConstants`: `const val ROUTINE_CARD_MAX_NAMES = 3`.

## Part B: last-done data
- Need, per `routineDayName`, the completion time of the most recent COMPLETED workout. Inspect the `workout_logs` entity first and use its real column names; completed means the same condition the app already uses for "completed workouts".
- DAO: one query returning (routineDayName, latest completion millis) grouped by day name, completed only. Repository (`WorkoutRepository` interface + impl): `fun observeLastDoneByDay(): Flow<Map<String, Long>>` (a Flow so the screen refreshes after a workout finishes). Map to a plain domain type or Map; never leak entities.
- Matching is by exact day name. If the user renames a day, its history no longer matches and shows "Not done yet": acceptable, mention in the report.

## Part C: Routine screen
Edit `RoutineSelectionViewModel`/`RoutineViewModel` (whichever holds the screen state) and `RoutineSelectionScreen`:
- State gains `lastDoneByDay: Map<String, Long>`; observe `observeLastDoneByDay()` alongside the saved routine.
- **Routine present:**
  - Header row: folder icon, routine name, count of days in parentheses (e.g. "Upper/Lower Split (4)"), and a "..." overflow menu with **Edit routine**, **Regenerate with AI**, **Build new routine**. Regenerate keeps its existing confirm dialog. "Build new routine" opens the editor in `new` mode; since this replaces the active routine on save, show a short confirm ("This will replace your current routine when you save.") before navigating.
    Remove the old standalone Edit/Regenerate buttons and the day tabs.
  - Below: a `LazyVerticalGrid` with 2 columns of day cards. Each card: day name (bold), `summarizeExercises(...)` in secondary text (max 3 lines), and a footer "Last done: <formatRelativeDay>" or "Not done yet". Equal-height rows are not required.
  - Tapping a card opens a `ModalBottomSheet` preview: day name, "Last done" line, full exercise list (name, "3 x 8-12 @ RIR 2.0" style summary using the exercise's own sets/rep range/target RIR), and a full-width **Start workout** button.
  - **Start workout** must call exactly the same code path the old day selection used to begin a workout (readiness handling, `pendingWorkout`, navigation). Do not reimplement it. If the old flow required a selected tab index, set it to the tapped day's index and then trigger the old start action.
- **No routine:** unchanged (Generate with AI, Build my own).
- Loading/error states for generation stay as they are.

## Part D: tests (pure JVM)
- `formatRelativeDay`: same date but different hours -> Today; just before and just after local midnight (use a fixed zone such as `Asia/Kuala_Lumpur`) -> Yesterday vs Today; 2 -> "2 days ago"; 13 -> "13 days ago"; 14 -> "2 weeks ago"; 59 -> "8 weeks ago"; 60 -> "2 months ago"; future time -> Today.
- `summarizeExercises`: empty, 1, exactly 3, 4 (+1 more), 10 (+7 more).
- If the repository has an existing fake used in tests, update it for the new method without weakening tests.

## Known limitations (leave as is)
- One active routine only. No folders of multiple routines.
- Renaming a day resets its "Last done".
- No History screen yet.
