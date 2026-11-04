# navigation-history report

Status: implemented, not committed, not run on a device or emulator.

## Verification (real output)
- `.\gradlew.bat assembleDebug --console=plain` -> `BUILD SUCCESSFUL`.
- `.\gradlew.bat testDebugUnitTest --console=plain` -> `BUILD SUCCESSFUL`.
- Tests, counted from `app/build/test-results/testDebugUnitTest/*.xml`: **296 run, 0 failures, 0 errors**.
  - Before: 268. After: 296 (28 new, no existing test changed).
  - New: `HistoryMathTest` (e1RM, `setScore`, `bestSet`, PRs, `weekStart`, `workoutsPerWeek`), `HistoryMappersTest`, `HistoryFormatTest`, `ProgressMathTest` (metrics, points, change, calendar helpers).
- Schema unchanged (version 5). No new dependency. `ClaudeAiClient.kt` and `local.properties` untouched.

## Plan answers (what the spec asked me to list)
- **Routes before:** `gate`, `profile`, `readiness`, `routine_selection?autoRegenerate`, `generate?autoStart`, `routine_editor/{mode}`, `workout`, `workout_summary/{workoutId}`.
- **"Completed":** `workout_logs.completedAtMillis IS NOT NULL` (the same filter `getRecentCompletedWorkouts` uses).
- **Columns used:** `startedAtMillis`, `completedAtMillis`, `routineDayName`. `workout_logs` stores no readiness, so `CompletedWorkout.readiness` is always null (the dot/pill code is in place but never shown).
- **Reused:** `WorkoutWithPerformances` (Room `@Relation`), `MasterExerciseDao.observeAll()`, the existing bodyweight rule (equipment type "Bodyweight"), the restyle components and formatters.

## Routes and tab back-stack behaviour
- **New routes:** `today`, `history`, `profile_hub`, `how_ai`, `workout_detail/{id}`, `exercise_progress/{id}`.
- **Start after the gate:** `today` (a missing profile still goes to `profile` first; first-run save lands on `today`).
- **Bar visible:** Today, Routine, History, Profile roots, Workout detail, Exercise progress, How AutoFit uses AI.
- **Bar hidden:** Readiness, Workout, Summary, Generate, Routine editor, exercise picker, Profile edit, gate.
- **Tab switching:** `popUpTo(today) { saveState = true }`, `launchSingleTop`, `restoreState`. Each tab keeps its own stack. Because Today is the base of the stack, back on any tab root returns to Today, and back on Today exits.
- **Detail screens** (Workout detail, Exercise progress) highlight the History tab; How AutoFit uses AI highlights Profile.
- **Readiness "Choose today's workout"** and Today's "Go to your routine" switch to the Routine tab.
- **Finishing:** Summary "Done" does `popBackStack(today)`, which removes the workout and summary. History is a live Room flow, so the new workout appears at once.

## Files
**New**
- Domain: `domain/history/HistoryModels.kt` (models + `HistoryRepository` port), `domain/history/HistoryMath.kt`; constants `E1RM_MAX_REPS`, `WEEK_START` in `AutoFitConstants.kt`.
- Data: `data/mapper/HistoryMappers.kt`, `data/repository/HistoryRepositoryImpl.kt`.
- Presentation: `navigation/AutoFitBottomBar.kt`; `today/TodayScreen.kt`; `profile/ProfileHubScreen.kt`, `profile/HowAiScreen.kt`; `history/` with `HistoryFormat`, `HistoryViewModel`, `HistoryScreen`, `CalendarSheet`, `WorkoutDetailScreen`, `ExerciseProgressScreen`, `ProgressMath`; `common/ui/charts/LineChart.kt`.
- Tests listed above.

**Changed**
- `AutoFitNavHost.kt` (bar, tabs, new routes), `AutoFitApplication.kt` (`historyRepository`), `WorkoutLogDao.kt` (two queries).

## Queries added
- `observeCompletedWithPerformances()`: all completed workouts with their sets, newest first (`@Transaction`). Commented as local history UI only.
- `observeWithPerformances(id)`: one completed workout. Exercise names and the bodyweight flag come from `MasterExerciseDao.observeAll()`, combined in the repository.
- The "Local history UI only. Never use for AI payloads" comment is at `HistoryRepositoryImpl.observeCompletedWorkouts` and the DAO query. No AI code calls either.

## Decisions and deviations
- **Exercise progress data.** The screen uses `observeExerciseHistory`, which filters the same completed-workout flow. PRs are computed per exercise from those sessions (`exercisePrs`), which matches the global result since PR logic is per exercise.
- **Calendar tap.** Tapping a workout day scrolls the list to that day's newest workout. The detail opens directly only when the whole history holds a single workout (where scrolling is pointless). The spec's wording ("scrolls ... or opens it when only one") was ambiguous; this reading keeps the checklist's "tapping a day jumps to it".
- **"Calendar" months.** From the first workout month to the current month, current month scrolled into view; future days are drawn in TextDisabled.
- **Metrics.** A bodyweight exercise that never carried added load shows "Reps" only. One that has carried load behaves like a weighted exercise ("Est. 1RM" and "Top weight").
- **Sessions the e1RM can't score** (weighted sets over 15 reps) are skipped on the e1RM chart; `bestSet` falls back to the heaviest set for display.
- **Same-day finishes.** Not applicable to History (each workout has its own row); only readiness rows share a date slot.
- **Profile hub.** "Body measurements" is hidden until its spec. The Health Connect row opens Readiness, where connecting lives.
- **Readiness "Profile" button** still opens Profile edit; the Profile edit screen's regenerate prompt navigates to the Routine tab with `autoRegenerate`.
- **PR pill in the "..." menu card** uses a shared `PrPill` (Ink pill).
- **Icons:** only core icons used (`Home`, `AutoMirrored.List`, `DateRange`, `Person`, `KeyboardArrowRight`, `MoreVert`).

## Could not verify
The owner emulator checklist (section 9) has not been run: opening on Today, tab position retention, the bar hiding during a workout, the new workout appearing at the top of History, PR chips and pills, the calendar and its jump, the progress chart, delete behaviour (and the next session's "Previous" using older data), the Profile hub, and back/rotation behaviour. Chart rendering and bar styling are unseen; previews compile but were not rendered.
