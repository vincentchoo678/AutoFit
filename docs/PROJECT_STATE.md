# AutoFit: project state and handoff

Last updated: 4 Nov 2026, after restyle-a, restyle-b and the Health Connect check. **If this file disagrees with the code, the code wins**; fix this file.
Rules for the coding agent live in `CLAUDE.md`. Planning notes and UX decisions live in `docs/UX_PLAN.md`. Each change was specified in `docs/*-spec.md` and reported in `docs/reports/`.

## 0. Status at a glance
- Deadline: about 9 Dec 2026 (5 weeks from 4 Nov).
- Done and committed: routine builder, routine-home, gestures-workout, swap-fix, restyle-a/b, RHR-classifier move, HC seeder, bodyweight-progression, auto-readiness, navigation-history, dashboard-measurements, polish, multi-routine, resume-workout, exercise-library, smart-workout, workout-refinements, loadable-weights, rest-notification, dark-mode, quality-tests (last one: 2 animation bugs to fix, then commit). Tests: **524 JVM** (2 ignored = the open bugs) + **31 instrumented** (10 migration, 16 DAO/SQL, 4 Compose UI smoke, 1 template). Inventory: `docs/reports/test-inventory.md`.
- Health Connect with real data: **PASSED** on the emulator (4 Nov) using the debug seeder: Green +1.7%, Yellow +5.0%, Red +8.3% against a 60 bpm baseline; repeated Red gives deload; cleared data and revoked permission both degrade to RIR-only without crashing.
- Next (queue, 11 Nov): cardio -> strong-import -> profile-v2 -> beginner-effort -> edit-workout -> routine-prompt -> adherence-review (supervisor approval) -> nfr-release. Specs in `docs/`. Supervisor meeting pending (see `docs/supervisor-meeting-checklist.md`, `docs/fyp-alignment.md`). Training principles: `docs/training-principles.md` (v0.4).

## 1. What AutoFit is
Android FYP app (Kotlin, Jetpack Compose, Room, Health Connect, cloud generative AI) that generates a workout routine for the user's profile
and then autoregulates every session: progressive overload from local maths, readiness flags (Green/Yellow/Red) from resting heart rate and RIR.

**Hybrid boundary (never blur):** local Kotlin does all arithmetic, readiness and load prescription (works offline). The cloud AI is used ONLY for
(a) initial routine generation and (b) exercise substitution suggestions. The AI never computes loads or readiness. For swaps, local code decides the acceptable candidates; the AI only chooses one of them.

## 2. Stack and build facts
- AGP 9 with built-in Kotlin (no `kotlin-android` plugin, no kapt; KSP 2.3.4). Room 2.8.5, Compose BOM 2026.09.00, Navigation 2.10.2, Health Connect client 1.1.0, OkHttp 4.12.0, kotlinx-serialization-json 1.9.0. minSdk 26, compileSdk/targetSdk 36, Java 17.
- Windows commands from the project root: `.\gradlew.bat assembleDebug --console=plain` and `.\gradlew.bat testDebugUnitTest --console=plain`.
- Claude API key: `CLAUDE_API_KEY` in `local.properties` (gitignored) -> `BuildConfig`. It ships inside the APK (accepted FYP trade-off, document in the report). `.claude/settings.json` denies the agent reading `local.properties`. Set a monthly spend limit on the Console key.
- Model strings in `ClaudeAiClient.kt` are maintained by the owner: do not change.
- Dev workflow: design and specs in a Claude chat; implementation and verification by Claude Code in Android Studio's terminal (`/implement-spec docs/<name>-spec.md`, reports to `docs/reports/`); the owner tests on the emulator (Pixel 8, API 37) without uninstalling and commits after each green task. Sonnet is enough for spec-driven work; switch to Opus only for stubborn bugs.

## 3. Architecture
Clean Architecture + MVVM + Repository. Manual DI in `AutoFitApplication` (no Hilt).
- `domain/`: pure Kotlin only (models, use cases, repository/service interfaces ("ports"), validators, pure helpers).
- `data/`: Room entities/DAOs, repository implementations, mappers, Health Connect, AI client + DTOs.
- `presentation/`: Compose screens and ViewModels exposing `StateFlow` state; navigation in `AutoFitNavHost`.
- Data enums/strings convert to domain with exhaustive `when` mappers, never `valueOf(name)`. All tunable numbers live in `domain/common/AutoFitConstants.kt`.
- User-facing AI error wording lives in `presentation/common/AiErrorMessages.kt` (exhaustive `when` over `AiFailureReason`), not in the domain.
- Swap pieces: domain `SwapCandidateSelector` (`selectSwapCandidates`), `SuggestExerciseSwapUseCase`, ports `SwapAiService` and `SwapCacheRepository`; data `ClaudeSwapAiService`, `SwapCacheRepositoryImpl`, `SwapPrompt.kt` (`buildSwapPrompt`, `parseSwapResponse`), `AiErrorMapping.kt` (`mapAiException`, `mapHttpStatus`). The old `data/ai/ExerciseSwapEngine` and `CloudAiRepository.getExerciseSwap` were removed (the engine used the DAO directly and could not be tested with fakes).
- Design system (restyle-a/b): tokens in `presentation/theme/` (`AutoFitColors`, `Theme`, `Type`; light only), shared composables in `presentation/common/ui/`, pure Locale.US formatters in `presentation/common/format/`, flag colours in `ReadinessColors.kt`. Pure text builders for screens (`ReadinessPresentation`, `RoutineHomePresentation`, `PrescriptionCallout`) are unit-tested.
- Navigation: bottom bar Today / Routine / History / Profile (`AutoFitBottomBar`); tabs keep their own stacks (`popUpTo(today){saveState}`, `restoreState`); back on a tab root goes to Today; the bar is hidden on Readiness, Workout, Summary, Generate, editor, picker and Profile edit. Summary "Done" pops to Today.
- History: `HistoryRepository` (domain port) / `HistoryRepositoryImpl`, DAO `observeCompletedWithPerformances` (commented LOCAL UI ONLY, never AI); `HistoryMath` (Epley e1RM up to 15 reps, `setScore`, `bestSet`, `detectPersonalRecords`: first session never a PR, max one PR per exercise per workout; `weekStart` Monday, `workoutsPerWeek`); shared Canvas `LineChart`.
- Routines: `RoutineRepository` (`observeRoutines`, `observeActiveRoutine`, `saveNew`, `setActive` (@Transaction), `rename`, `duplicate`, `delete`), `RoutineLibrary.saveNew(routine, source, activate)`, `validateRoutineName` (1-40 chars). Generate / Regenerate / Build always save a NEW routine (nothing is overwritten). "Last done" and "Up next" match `routineId` + day name.
- Resume: `ResumeLogic.kt` (`classifyUnfinished` with `RESUME_MAX_AGE_HOURS = 12`, `ResolveUnfinishedWorkoutUseCase`, `SaveUnfinishedWorkoutUseCase`, `planResume`, `startDecision`); every workout start goes through `requestStart` in the nav host, so only one unfinished workout can exist. Progression reads (`getLastPerformanceForExercise`, `getRecentPerformancesForExercise`) use COMPLETED workouts only.
- Exercise library: 184 seeded exercises (Chest 23, Back 30, Shoulders 28, Arms 29, Legs 49, Core 25; original 84 names pinned by a test) + custom exercises (`isCustom`; create/edit; no rename because routines store names; delete only when unused). **Custom exercises are never sent to the AI** (excluded from the generation allowed list, the last-two-workouts payload and AI swap candidates; swapping away from a custom exercise is local-only). Swap candidates are ranked (same compound/isolation, same equipment type, then name); only the AI list is capped at 20.
- Settings (`SettingsRepository` on SharedPreferences): auto warm-ups, bar weight, plates owned, default rest (compound 2:00 / isolation 1:30), rest notifications, theme (System/Light/Dark).
- Smart workout: `planWarmups` (40/60/80 %, first compound per muscle, working weight >= 30 kg, barbell steps loadable via `platesPerSide`, never saved or counted), `platesPerSide` plate calculator, `toLoadableBarbellWeight` (after the unchanged overload maths, barbell only: increases always go up, reductions always go down, ties to the lighter; callout shows the actual % and a "Rounded to ..." note).
- Workout refinements: collapsible warm-ups, rest steps of 5 s with hold-to-repeat, "Add 2:00 rest" / "Reset", Finish sheet with Automatic or manual times (`validateWorkoutTimes`: <= 6 h, >= 1 min, <= 30 days back, no future, no crossing midnight); a backdated workout saves no readiness row; "Edit date and time" in Workout detail; bottom "Finish workout"; completion animation (ring, check, haptic, count-up, PR chip; tap to skip; skipped with reduced motion).
- Rest notification: `RestTimerService` (foreground service type `specialUse`, subtype "Workout rest timer"), app-owned `RestTimerHolder` (the ViewModel stays the source of truth), channels "Rest timer" (silent countdown chronometer, +15s / Skip) and "Rest over" (high, vibration), `POST_NOTIFICATIONS` asked on the first rest, no double vibration in the foreground.
- Dark mode: `AutoFitPalette` via `AutoFitTheme.colors` (no hard-coded colours outside the theme), dark palette >= 4.5:1 contrast (tested).
- Readiness classification: `classifyRirDelta` and `classifyRhrDeviation` are public pure domain functions used by both `EvaluateReadinessUseCase` and the Readiness screen (one copy of each rule).
- Debug tooling: `data/healthconnect/DebugRhrSeeder.kt` + a "Test data (debug)" card on Readiness (only when `BuildConfig.DEBUG`); write permission declared only in `app/src/debug/AndroidManifest.xml`. The card uses the seeder from `AutoFitApplication` directly, deliberately outside the ViewModel (debug-only).
- Source folders were originally dumped flat under `com/autofit`; a PowerShell script moved files into folders matching each file's `package` line.

## 4. Database (Room, version 8, schemas exported to `app/schemas/`; migrations listed in `AppDatabase.MIGRATIONS`)
Tables: `workout_logs`, `exercise_performances` (one row per SET; `targetRir` nullable; cascade-deleted with their workout log), `readiness_history`, `master_exercises` (84 seeded exercises, each with `requiredEquipment` and `primaryMuscleGroup`),
`exercise_swap_cache`, `saved_routines` (many routines; `routineName`, `routineJson`, `isActive` (one active), `createdAtMillis`, `source` AI/CUSTOM/UNKNOWN), `user_profile` (single row, id = 1), `body_measurements` (WEIGHT/BODY_FAT/WAIST, value, measuredAt). `workout_logs.routineId` is nullable with NO foreign key (null = quick workout; deleting a routine never touches history).
Migrations: 1->2 saved_routines; 2->3 user_profile; 3->4 requiredEquipment + trainingLocation (also clears the old profile row on purpose); 4->5 targetRir; 5->6 body_measurements; 6->7 `saved_routines.source` (existing rows UNKNOWN) + `workout_logs.routineId` (legacy workouts back-filled with the routine active at migration); 7->8 `master_exercises.isCustom` (default 0). Every migration and the full 1->8 chain are covered by instrumented `MigrationTestHelper` tests.
No destructive migration (it can skip the seed callback). The exercise library is synced at every app start by name, preserving ids (history references them).
Only dashboard-measurements (v6) and multi-routine (v7) changed the schema; migrations are not JVM-tested and were checked on the emulator by updating over existing data.

## 5. Behaviour decisions (documented, do not "fix" without asking)
- **Readiness fusion:** RHR deviation vs 7-day baseline (<=3% fresh, <=7% moderate, >7% fatigued) and RIR delta (>=0 fresh, >=-1 moderate, < -1 fatigued); worst signal wins; no RHR data means RIR-only fallback. RIR classification is a shared pure function `classifyRirDelta`.
- **Overload:** Green +2.5% to 5% (beginner base 5.0, intermediate 2.5, +0.5 per RIR surplus capped, so intermediate tops out at 4.0%); Yellow: +1 rep if the RIR target was met, else maintain; Red: -15%; two or more consecutive Reds: deload (-20% load, reps x0.7 = "70% volume"; the set count is NOT cut). Weights round to 1.25 kg.
- **Bodyweight overload (rep-based):** applies when the exercise is bodyweight and last session's best set had 0 added kg (`PrescribeOverloadUseCase` routes; `prescribeBodyweightReps`, `OverloadBasis.REPS`). Green +1 rep (+2 with RIR surplus >= 2), Yellow +1 rep if the RIR target was met else hold, both capped at the rep-range top (then "add 2.5 kg or keep at max reps", `topOfRange`); Red reps x0.85; deload reps x0.80 (sets unchanged); minimum 1 rep. With added load the weighted path is used on the added kg.
- `consecutiveRedFlags` counts consecutive EVALUATIONS, not calendar days. Readiness reasoning text is regenerated from stored numbers.
- **Readiness not evaluated TODAY defaults to YELLOW** (the workout uses only today's assessment, never an older one).
- **Automatic readiness (auto-readiness):** `AssessReadinessUseCase` gathers today's RHR (only if HC is granted) + `sessionRirDelta` of the last completed session (via `getLastCompletedSessionSummary`, not the AI path) if it finished within `RIR_SIGNAL_MAX_AGE_DAYS = 7`, then calls the unchanged `EvaluateReadinessUseCase` (a missing signal is neutralised: RHR-only passes RIR delta 0; RIR-only passes an empty baseline). No signals = YELLOW "Not enough data yet". Assessing never saves; `FinishWorkoutUseCase` saves the assessment used, so the red streak counts red SESSIONS (`consecutiveReds` = saved streak + 1 if current is Red; deload at 2). No manual steppers or Evaluate button.
- New readiness rows store `targetRir = 0`, `actualRir = RIR delta`, so delta = actual - target holds for old and new rows. `readiness_history` has a unique date index, so two workouts finished on one day share one row (the streak still counts both).
- A swapped or newly added exercise computes its prescription from its own history (shared `buildNewExerciseState`). First-time exercises need a manually entered starting weight.
- **Token pruning:** routine-generation payloads contain only profile metadata plus the last two completed workouts, compressed per exercise (top weight, rep range, average RIR, set count), plus the allowed exercise names. Swap payloads send no history: profile metadata, the current exercise and the candidate names only.
- **Guardrails (fail closed):** every AI exercise name must exist in the master list AND be in the allowed list sent (the equipment-filtered library); otherwise the whole routine is rejected. Malformed or truncated AI output is `INVALID_RESPONSE`. Manual (custom) routines bypass the AI guardrail by construction (picked from the library).
- **Swaps:**
  - Candidates = same `primaryMuscleGroup`, available with the user's equipment (`MasterExercise.isAvailableWith`), excluding the current exercise and any exercise already in the workout; sorted by name; capped at `MAX_SWAP_CANDIDATES = 20`. Candidates use the equipment loaded when the workout started.
  - No candidates -> "no alternative matches your equipment", with no cache read and no AI call.
  - Cache-first: all cached rows for the exercise are checked against TODAY's candidates; stale rows are skipped (not deleted) and overwritten by the next valid AI answer.
  - The AI must return a name from the candidate list (case-insensitive, no fuzzy matching), else `HALLUCINATED_EXERCISE`. The canonical master-list name is used. The cache is written only after validation.
  - Manual picks from the fallback list are never cached.
  - A swap replaces the exercise for the current session only; the saved routine is unchanged.
  - Swap is disabled while any set of that exercise is ticked (so logged sets are never re-attributed).
- **AI failures:** `AiFailureReason` includes `NETWORK`, `TIMEOUT`, `RATE_LIMITED` (429), `AUTH` (401/403), `SERVER` (5xx/529), `INVALID_RESPONSE` (also covers max_tokens truncation), `HALLUCINATED_EXERCISE`, `UNKNOWN`. Raw exception text goes only to `Log.w` (no headers, no key) and never reaches the UI.
- AI client: `MAX_TOKENS = 4096` (2048 truncated routines), 90 s read timeout.
- **Equipment model:** profile is Gym (everything) or Home (ticked equipment from dumbbells, barbell & plates, bench, pull-up bar, resistance bands, kettlebell; bodyweight always included). Each exercise declares required equipment; available iff all requirements are owned.
- Health Connect is optional and lazy: permission is requested from the Readiness screen on user tap; any failure degrades to RIR-only.
- **Workout gestures (owner decisions, final):** swiping a set deletes the set and its rest divider; rest is removed separately by swiping that set's rest divider (shows "No rest", the set stays); swiping a ticked set is allowed (unlog + renumber in one repository transaction); at least one set per exercise is kept. Leaving a workout asks "Discard workout?" and deletes the session (no resume feature).

## 6. What is built (screens)
All screens follow the ui-design-v3 mockups (monochrome, colour only for readiness flags); built features were kept where the mockups predate them.
- **Profile setup** (first launch gate, editable later): experience, goal, days/week, Gym/Home + equipment. Changing the profile with a saved routine offers "Regenerate now / Keep".
- **Readiness (read-only):** assesses on open/resume/permission result; HC connect card, state card, stats, prescription card (deload adds the volume card), "Based on" card (RHR line, last-session effort line, or not-enough-data), Choose today's workout / Start deload session, debug test-data card in debug builds.
- **Today:** unfinished-workout card (Resume/Discard, or Save it/Discard after 12 h), automatic readiness card, Up next (active routine) with Start, Start an empty workout, this week's circles + goal streak, local insights (template text, no AI), workouts-per-week bar chart with goal line, Body card (weight + 30-day change + sparkline + quick log), recent personal bests.
- **Routines tab:** active routine (Built for you / Your routine, Active chip, day grid, preview, Start), Start an empty workout, Other routines (Set as active, Edit, Rename, Duplicate, Delete), New routine (Generate with AI / Build my own / Duplicate) with a "Make active?" dialog; editor has a routine name field and Move day left/right.
- **Body measurements:** weight, body fat, waist; log sheet with validation; detail chart + swipe-delete. Not used by any algorithm and never sent to the AI.
- **History:** month-grouped workout cards (duration, volume, PR chip, best set per exercise, PR pills), Calendar sheet (workout days, jump to day), Workout detail (all sets, PR pill, delete with confirm), Exercise progress (Est. 1RM / Top weight / Reps chart, stats, session list).
- **Profile hub:** training-profile card with Edit, Health Connect status row, How AutoFit uses AI (static transparency page), app version. Body measurements row.
- **Routine home:** routine "folder" header with name and day count, "..." menu (Edit routine, Regenerate with AI with confirm, Build new routine); two-column grid of day cards (day name, exercise summary, "Last done" or "Not done yet"); tapping a card opens a preview sheet with Start workout. Empty state keeps Generate with AI / Build my own.
- **Routine editor + exercise picker:** days, sets, rep range, target RIR, equipment-aware picker, validation; swipe an exercise card to delete; long-press drag to reorder.
- **Workout:** row per set (Set | Previous | kg/+kg | Reps | RIR | tick), tick/untick = log/undo, rest divider under each set, per-exercise rest timer (3:00 compound, 1:30 isolation, editable, vibrates), running duration, swipe to delete sets and rest, long-press reorder mode, Add Exercises (picker), Cancel/Discard workout (deletes the session), finish confirmation, today's readiness line, bodyweight "+kg" column with reps-only Previous.
- **Swap sheet** (mockup 11): Loading / Suggestion (Confirm, Cancel, "Saved suggestion" caption when cached) / Failed with friendly message + candidate list / Pick from a list / No candidates.
- **Workout summary:** duration, sets, volume, session effort vs target RIR, per-exercise best sets.
- **Generate screen** (`generate?autoStart=` route, shares `RoutineViewModel`): idle (profile chips, "Only your last two sessions are sent"), loading ("Checking every exercise against the library"), failed (friendly message; for a hallucination the rejected name is shown, via `AiOutcome.Failure.rejectedName`). Back while loading cancels.
- Workout shows a session progress bar, a prescription callout per exercise (flag-tinted), "Swapped in" / "Added" chips, styled tick states and rest dividers.
- Tests: 524 JVM (domain, mappers, presentation text, ViewModels with fakes and `MainDispatcherRule`) + 31 instrumented (migrations, DAO/SQL rules, Compose UI smoke). See `docs/reports/test-inventory.md`.

## 7. Known gaps and limitations (for the report)
1. Bodyweight progression is rep-based; no progression to harder variations, and "add load" is only a suggestion (home users may have no way to add weight).
2. Resume does not remember swaps made before an interruption (the swapped-in exercise comes back as an extra exercise); typed-but-unticked values are not restored. The "progression reads completed workouts only" rule lives in SQL and is checked on the emulator, not by a JVM test.
3. Rest timer: no background notification; vibration only while the process is alive. No ViewModel or UI tests (ViewModel wiring is checked on the emulator only). Room migrations are not JVM-tested.
4. Health Connect was verified with seeded data on the emulator, not with a real wearable. "Skip for now" applies to the Readiness screen only (the Workout still reads HC if granted). Two workouts finished on one day share one readiness row (the streak still counts both).
5. Light theme only (no dark mode, no dynamic colour).
6. Baseline bpm is not stored, so it shows "--" after an app restart (the Resting HR % still shows).
7. Routines saved before v7 have source UNKNOWN (shown as "Your routine"). Day reordering uses Move left/right buttons, not drag. History cards do not show the routine name or a readiness dot (workout logs store no readiness flag). Measurements cannot be backdated.
8. Swap candidates use the equipment loaded at workout start. Domain `SwapSource` shares its name with the data enum (import alias). Back/biceps are thin in the 84-exercise library for no-equipment users.
9. HTTP error mapping (429/529, timeouts) is unit-tested but not seen against real API responses. Back during generation discards the result, but the HTTP call may still finish (and be billed).
10. Editor validation messages are listed at the top, not under each item. Reorder-mode buttons sit under the list, not in the drag overlay.
11. The Claude API key ships in the APK (accepted FYP trade-off). The mockup's free-text "Anything to mention?" box was not built (it would add user text to the AI payload).
12. `RoutineIssue.message()` puts UI wording in the domain layer; the debug seeder card bypasses the ViewModel (debug-only).
13. Muscle groups are broad (Arms = biceps + triceps, Legs = quads + hamstrings + glutes), so swap lists can mix them.
14. Light-mode contrast: the amber Moderate headline (about 4.06:1) and grey text on Fill (4.13:1) are under 4.5:1 unless the amber fix was applied.
15. A manually timed workout cannot cross midnight. Dumbbells and machines keep 1.25 kg rounding (only barbells are snapped to loadable weights).
16. The rest notification uses the `specialUse` foreground-service type, which would need a Play Console declaration if published. Instrumented tests ran on one emulator (Pixel 8, API 37) only. The "auto-start generation once" rule lives in the nav host and is checked on the emulator only.

## 8. Plan to the deadline (about 9 Dec)
1. Week of 4 Nov: commit the seeder; take report screenshots (section 9); optional last feature: rep-based progression for bodyweight exercises (pure domain + tests) if started by 11 Nov.
2. **Code freeze 21 Nov.** After that only bug fixes.
3. Weeks of 11 and 18 Nov: report chapters on design and implementation (architecture diagram, hybrid boundary, guardrails, token pruning, cache-first swaps, readiness and overload algorithms).
4. Week of 25 Nov: testing and evaluation chapter (unit-test table, emulator test cases incl. the HC check, mockup vs build), limitations and future work (section 7, History screen, rest notification, real-wearable testing).
5. Week of 2 Dec: proofread, demo video/recording, buffer.

## 9. Design assets
Mockups `ui-design-v3` (11 SVG screens, 360x800) are in `docs/design/ui-design-v3/`. Report screenshots go in `docs/screenshots/`, named with the mockup number (e.g. `05_workout.png`), so the report can show mockup vs build. Clean fake-data images can be taken from the `@Preview`s listed in the restyle-a/b reports; use emulator captures where real data matters (readiness with seeded HC data, workout mid-session).

## 10. How to continue in a new chat
Open with: "I'm continuing the AutoFit FYP. I'm attaching docs/PROJECT_STATE.md, docs/UX_PLAN.md and CLAUDE.md. Work as Senior Android Architect: you write specs, my local Claude Code implements them. First task: <task>." Attach any spec or report relevant to the task.
