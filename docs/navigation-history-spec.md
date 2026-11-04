# Spec: navigation-history (bottom bar, History, workout detail, personal records, exercise progress, Profile hub)

Save as `docs/navigation-history-spec.md`. Run with `/implement-spec docs/navigation-history-spec.md`.
Report to `docs/reports/navigation-history-report.md`. Run order: after `bodyweight-progression` and `auto-readiness` are committed. The Today tab is a placeholder here and is built in `dashboard-measurements`.

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- `domain/` stays pure Kotlin (kotlinx.coroutines `Flow` is allowed if the domain already uses it). New numbers in `AutoFitConstants.kt`.
- No schema change (version 5). New DAO queries are fine. No new dependencies (use `material-icons-core`; if `material-icons-extended` is already in the build you may use it, otherwise do not add it). Charts are drawn with Compose `Canvas`.
- Reuse the restyle-a/b theme, components and formatters. Light theme only.
- Never weaken or delete existing tests.
- **Hybrid boundary / token pruning:** History reads ALL completed workouts, which is fine for LOCAL screens only. Add a comment at the new repository method: "Local history UI only. Never use for AI payloads; the AI path is getRecentCompletedWorkouts(limit = 2)." No AI code may call it.
- Plan first: list the nav graph routes today, how "completed" is defined for `workout_logs` (the flag/column `getRecentCompletedWorkouts` uses), which columns exist for start/end time, day name and readiness (if any), and the existing summary-building code you can reuse.

## 1. Information architecture
Bottom bar with 4 tabs: **Today** (start destination after the profile gate), **Routine** (existing routine home), **History**, **Profile**.
- Bar visible: the 4 tab roots, Workout detail, Exercise progress and "How AutoFit uses AI".
- Bar hidden (full-screen): Readiness, Workout, Workout summary, Generate, Routine editor, exercise picker, Profile edit.
- Each tab keeps its own back stack (`saveState`/`restoreState`, `launchSingleTop`). Back on a tab root goes to Today; back on Today exits.
- Today placeholder for now: a screen with `ScreenHeader` "Today", the current automatic readiness flag (from `AssessReadinessUseCase`, auto-readiness spec) as a `FlagCard` that opens Readiness, and "Go to your routine" (-> Routine tab). It is replaced in spec 3.
- Readiness (read-only since auto-readiness): "Choose today's workout" now switches to the Routine tab.
- Finishing a workout: Summary "Done" returns to the Today tab root (clearing the workout and summary from the stack). The finished workout must appear in History immediately.

Bar styling: white container, 1 dp Divider line on top, no indicator pill (transparent indicator). Selected = Ink icon + Ink SemiBold 12 sp label; unselected = TextSecondary. Icons from core: Today `Icons.Filled.Home`, Routine `Icons.AutoMirrored.Filled.List` (or `List`), History `Icons.Filled.DateRange`, Profile `Icons.Filled.Person`.

## 2. Domain (pure, tested)
### 2.1 Models (adapt to existing ones; do not duplicate)
`CompletedWorkout(id, dayName, startedAt, finishedAt, durationMinutes, exercises: List<CompletedExercise>, readiness: ReadinessLevel?)` and `CompletedExercise(exerciseId, name, isBodyweight, sets: List<LoggedSet>)`, `LoggedSet(setNumber, weightKg, reps, rir)`. Readiness only if the log already stores it; otherwise always null (no schema change).

### 2.2 Estimated 1RM and personal records
- `estimatedOneRepMax(weightKg, reps)`: Epley, `weight * (1 + reps / 30.0)`; for `reps == 1` return weight; for `reps > E1RM_MAX_REPS` (15) return null (unreliable). Comment WHY.
- A set's **score**: weighted exercise = e1RM; bodyweight with 0 added kg = reps; bodyweight with added kg = e1RM of the added load (so +kg sets compare among themselves). Keep this in one function `setScore(exercise, set)`.
- `detectPersonalRecords(workoutsOldestFirst)`: for each exercise, walk sessions in time order; a set is a PR when its score beats the best score of ALL EARLIER sessions of that exercise. The exercise's **first session never counts** as PRs. Only the best set per session can be the PR (at most one PR per exercise per workout). Returns a set of (workoutId, exerciseId, setNumber).
- `bestSet(exercise)`: the set with the highest score (ties: later set number loses).

### 2.3 Week helpers (used by spec 3 too)
- `weekStart(date)` with Monday start (`AutoFitConstants.WEEK_START = DayOfWeek.MONDAY`).
- `workoutsPerWeek(dates, today, weeks)`: list of (weekStart, count) for the last `weeks` weeks including the current one, oldest first, zero-filled.

### 2.4 Repository port (domain interface) + implementation (data)
`HistoryRepository`: `observeCompletedWorkouts(): Flow<List<CompletedWorkout>>` (newest first), `observeCompletedWorkout(id): Flow<CompletedWorkout?>`, `observeExerciseHistory(exerciseId): Flow<List<CompletedExercise + date + workoutId>>`, `deleteWorkout(id)` (existing `deleteById`; performances cascade). Use a Room `@Relation` or one joined query; mappers in `data/mapper/` with exhaustive `when`s.
Note in a comment: deleting a workout also removes it from progression inputs (last performance), which is intended.

## 3. History tab
- `ScreenHeader` title "History"; top-right `TextAction` "Calendar".
- List grouped by month: Caption overline "NOVEMBER 2026" (uppercase, letter-spaced).
- **Workout card** (`AppCard` on white with 1 dp Divider border, radius 14, like the workout exercise blocks):
  - Row 1: day name (17 sp SemiBold) + readiness dot (flag colour) if known; right: "..." menu (Delete).
  - Row 2: date "Tuesday, 3 Nov" + start time, TextSecondary.
  - Row 3 stats (13 sp): duration "50 min" / "1 h 22 min", volume "7,821 kg" (hide when 0), "<n> PRs" only when n > 0 (shown as an Ink `InfoChip` "3 PRs").
  - Exercise rows (max 5, then "+<n> more"): left "<sets> × <name>" (ellipsis), right best set "120.0 kg × 10", bodyweight "20 reps", "+5 kg × 17". PR rows get a small Ink "PR" pill.
  - Tap -> Workout detail.
- Empty state: `AppCard` "No workouts yet. Finished workouts appear here." + `PrimaryButton` "Go to your routine".
- **Calendar sheet** (`AutoFitSheet`): month grid Monday-first, months scrolling back to the first workout month, current month at the bottom (scrolled into view). Day cell 36 dp: workout days = Ink circle, white number; today = 1.4 dp Ink outline; future days TextDisabled; others Ink text. Tapping a workout day closes the sheet and scrolls the list to that workout (or opens it when only one). Header "Calendar" + close.
- Delete (menu): dialog "Delete this workout?" / "Its sets are removed from your history and from future progression." Delete (Fatigued) / Cancel.

## 4. Workout detail
- Header: day name (30 sp Bold), subtitle "Tuesday, 3 Nov 2026, 18:05", readiness `FlagPill` if known.
- Stats row (`StatBlock`): Duration, Volume, Sets, PRs.
- Per exercise: name (17 sp SemiBold, tappable -> Exercise progress, with a chevron), then set rows: "1" | "84.0 kg × 8" (bodyweight "20 reps", "+5 kg × 17") | "RIR 2" | "PR" pill on the PR set. Swapped/added information is not stored, so do not show it.
- "..." menu: Delete (same dialog; after delete, pop back).

## 5. Exercise progress
- Header: exercise name, subtitle "<muscle group>, <equipment>".
- Metric `ChoiceChip`s: weighted -> "Est. 1RM" (default) and "Top weight"; bodyweight without load -> "Reps" only.
- `StatBlock` row: "Best" (best score formatted: "102.4 kg e1RM" / "25 reps"), "Sessions", "Change" over the shown range (first vs last value, signed %, TextSecondary; colour none).
- **Line chart** (new shared `LineChart` in `presentation/common/ui/charts/`): Canvas, height 200 dp, Ink 2 dp line, 4 dp Ink dots, PR points as 6 dp Ink dots with a white centre, light Divider grid lines (3), y labels min/max (Caption), x labels first and last date. Fewer than 2 points: show "Log this exercise twice to see a trend." Provide `contentDescription` summarising first value, last value and change.
- Caption under the chart: "Estimated 1RM uses the Epley formula (sets up to 15 reps)."
- Session list (newest first): date, best set, "PR" pill. Tap -> that Workout detail.

## 6. Profile tab (hub)
- `ScreenHeader` "Profile".
- **Training profile card** (`AppCard`): experience, goal, days a week, equipment (Full gym / Home: list). `TextAction` "Edit" -> existing Profile edit screen.
- Rows (list rows with a chevron, Divider between): "Health Connect" with status on the right ("Connected" / "Not connected" / "Not available") -> opens Readiness (where connecting lives); "Body measurements" (added in spec 3; hide until then); "How AutoFit uses AI" -> a static screen.
- **How AutoFit uses AI** screen (static text, good for the report and examiner): three short sections: "What the AI does" (builds your first routine; suggests swaps from a list your phone prepares). "What stays on your phone" (all load maths, readiness, history, measurements; works offline). "What is sent" (your profile, the last two workouts summarised per exercise, the allowed exercise names; never your full history, heart rate or measurements). "Safety checks" (every exercise the AI names must be in your library, or the whole answer is rejected).
- Footer Caption: app version from `BuildConfig.VERSION_NAME`.

## 7. Tests (JVM)
- e1RM: 100 kg × 1 = 100; 100 × 10 = 133.3 (±0.1); reps 16 -> null.
- `setScore`: weighted, bodyweight 0 kg (reps), bodyweight +5 kg.
- PRs: first session none; second session better -> one PR; equal score -> no PR; worse -> none; two exercises independent; only one PR per exercise per workout; bodyweight reps PR.
- `bestSet` ties.
- `weekStart` (Monday, Sunday, across a year boundary); `workoutsPerWeek` zero-fills and orders oldest first.
- Mapper tests for the new history mapping (one workout with two exercises, ordering by set number).
- Format helpers you add (duration "50 min", "1 h 22 min"; month header).

## 8. Verification and report
Build + unit tests, real results, do not commit. Report: routes and tab back-stack behaviour, files, queries added, decisions, test counts.

## 9. Owner emulator checklist (do not uninstall)
1. App opens on Today (placeholder); tabs switch and keep their position (scroll History, switch tab, come back).
2. Start and finish a workout from Routine: bar hidden during the workout; the workout appears at the top of History.
3. History card: stats, best sets, PR chip after beating a previous best; Calendar marks the days; tapping a day jumps to it.
4. Workout detail: PR pill on the right set; tap an exercise -> progress chart with points per session.
5. Delete a workout -> gone from History, calendar and progress; next session's "Previous" uses the older workout.
6. Profile tab: card shows the profile, Edit works, Health Connect status correct, "How AutoFit uses AI" opens.
7. Back from a tab root goes to Today; back on Today leaves the app; rotation keeps the current tab.
