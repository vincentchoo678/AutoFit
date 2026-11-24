# AutoFit: project state and handoff

Last updated: 13 Nov 2026, after routine-drag. **If this file disagrees with the code, the code wins**; fix this file.
Rules for the coding agent: `CLAUDE.md` (the contract). Training rules: `docs/training-principles.md` (v0.4). Each change has a `docs/<name>-spec.md`
and a `docs/reports/<name>-report.md`; the reports hold the details this file only summarises.

## 0. Status at a glance
- Deadline: FYP Project II, about 9 Dec 2026. Planned code freeze: **21 Nov** (bug fixes only after that).
- Rubric: system 50, report 30, presentation 10, progress 10. AI use must be disclosed in the report.
- **Done and committed** (all checked on the emulator by the owner): everything up to quality-tests (see section 6), then cardio, workout-flex,
  strong-import, progress-polish (+ fix), profile-v2, beginner-effort, edit-workout, routine-prompt (+ fix), import-fix,
  routine-prompt-v3, nav-regenerate-fix, nfr-release (evidence, security audit, perf script), release-docs (R8, README, user guide),
  demo-mode (debug), ui-polish-2, routine-tweaks, history-routine, routine-folders (DB v13), routine-drag.
- **Tests (13 Nov): 1,120 JVM unit tests, 112 instrumented, all passing** (instrumented: migrations, DAO/SQL rules, import rules, Compose UI
  smoke, NFR-01 maths timing). Lint: 0 errors.
  Inventory: `docs/reports/test-inventory.md` (last regenerated at strong-import; regenerate before the testing chapter).
- **Open owner checks:** release APK smoke test + release perf re-run on a SECOND emulator (release-docs checklist).
- **Remaining spec:** `adherence-review-spec.md` (ONLY after supervisor approval; meeting about 16 Nov; drop to future work if later than ~17 Nov).
  NFR evidence: `docs/reports/nfr-evidence.md`, `security-audit.md`, `perf-results.md`. Optional: add Chest Dip / Back Extension to the library; local "How to" sheet (free-exercise-db, public
  domain); fully local swap (compare against the AI swap for the report).
- **Other to-dos:** supervisor meeting (`docs/supervisor-meeting-checklist.md`: AI-use disclosure, cardio scope change, adherence-review approval,
  NFR-02 token reframing); GitHub v1.0.0 private repo (secret scan first, never commit `local.properties`); report (architecture and readiness
  data-flow diagrams, testing chapter, light and dark screenshots); `docs/dev-log.md` and `docs/meetings.md`.

## 1. What AutoFit is
Android FYP app (Kotlin, Jetpack Compose, Room, Health Connect, Claude API). It generates a weekly routine for the user's profile and then
autoregulates every session: progressive overload from local maths, readiness flags (Green / Yellow / Red) from resting heart rate and RIR or effort.

**Hybrid boundary (never blur):** local Kotlin does all arithmetic, readiness and load prescription (works offline). The cloud AI does ONLY
(a) routine generation (structure: split, exercises, sets, rep range, target RIR, cardio minutes and effort), (b) swap suggestions (it picks one of
the locally chosen candidates), and (c) later, if approved, a bounded adherence revision. It never computes or receives weights for prescription.

## 2. Stack, build and workflow
- AGP 9 with built-in Kotlin (no `kotlin-android`, no kapt; KSP). Room 2.8.5, Compose BOM 2026.09.00, Navigation 2.10.2, Health Connect 1.1.0,
  OkHttp 4.12.0, kotlinx-serialization 1.9.0. minSdk 26, target/compile 36, Java 17. Test-only: room-testing, androidx.test runner/core 1.7.0,
  coroutines-test, espresso 3.7.0 (3.6.1 crashes on API 37).
- Windows, project root: `.\gradlew.bat assembleDebug`, `.\gradlew.bat testDebugUnitTest`. Instrumented: `assembleDebugAndroidTest`, install both
  APKs with `adb install -r`, then `adb shell am instrument -w com.autofit.test/androidx.test.runner.AndroidJUnitRunner`.
  **Never a Gradle `connected*` task** (it uninstalls the app and wipes emulator data). `adb` is not on PATH by default:
  `$env:Path += ";$env:LOCALAPPDATA\Android\Sdk\platform-tools"`.
- API key (api-proxy, 24 Nov): AI calls go to the Cloudflare Worker `backend/proxy/` at `AI_BASE_URL` (default `https://api.autofitmy.com`)
  with the user's Firebase ID token; the Worker adds the Anthropic key server-side. Release builds contain NO key. `CLAUDE_API_KEY` in
  `local.properties` (gitignored) is compiled in only for a debug build that also sets `USE_DIRECT_KEY=true` (owner testing, evaluation).
  Model strings in `ClaudeAiClient.kt` are owner-maintained. `docs/private/` (owner's Strong CSV) is gitignored and never read by Claude Code.
- Workflow: specs written in a Claude chat (Senior Android Architect role) -> local Claude Code `/implement-spec docs/<name>-spec.md` (plan mode,
  build + tests, report in `docs/reports/`, no commit) -> owner reviews, tests on the Pixel 8 emulator (API 37) without uninstalling, commits.
- Commit history caveat: until 12 Nov the app code since quality-tests was uncommitted (only docs were); commit `d075bab` holds all of it at once.

## 3. Architecture
Clean Architecture + MVVM + Repository, manual DI in `AutoFitApplication`.
- `domain/` pure Kotlin (models, use cases, ports, validators); `data/` Room, repositories, mappers, Health Connect, AI client and DTOs;
  `presentation/` Compose screens + ViewModels exposing `StateFlow`. Data enums map to domain enums with exhaustive `when` (never `valueOf`).
  All tunable numbers in `domain/common/AutoFitConstants.kt` (including every number in the routine prompt).
- **AI generation path:** `RoutinePayloadBuilder` (profile incl. experienceDescription, trainingLocation, age, gender, dailyActivity; last two
  completed workouts compressed; `allowedExercises` and `allowedCardio`, equipment-filtered, never custom) -> `ClaudeAiClient` (system prompt
  `data/ai/prompt/RoutinePrompt.kt`, `ROUTINE_PROMPT_VERSION = 2`; structured outputs via `output_config.format` with the schema from
  `RoutineSchema.kt`, exercise names as an enum; thinking disabled; `max_tokens` 8192; anthropic-version 2023-06-01, no beta header; one retry
  without the enum on HTTP 400 "Schema is too complex") -> DTO parse -> `validateRoutineStructure` (hard rules [H]) -> master-list + allowed-list
  guardrail. A structure failure gets ONE repair call with a note ("Day count was 6, must be 4."); hallucinated names, network errors and
  unreadable answers are never retried. Soft targets [S] only produce the "A few gentle reminders" card (routine screen and editor).
- **Swap path:** `selectSwapCandidates` (same muscle group, equipment-available, not already in the workout, ranked) -> cache-first
  (`ExerciseSwapCacheDao`) -> AI picks one (`max_tokens` 4096, no `output_config`) -> validated -> cached. Swaps away from custom exercises are local.
- **Import:** `domain/importing/` (RFC 4180 parser, `buildImportPlan`, `resolveImport`, `matchStrongName`: exact -> "<Movement> (<Equipment>)" ->
  alias table, never fuzzy; "Assisted" matches exactly only). Imported workouts are completed, `routineId = null`, tagged `importSource` /
  `importBatchId`, removable per batch (also removes the unused custom exercises it created). Strong RPE becomes RIR with `rirSource = IMPORTED_RPE`.
- **History / progress:** `HistoryMath` (Epley e1RM, PRs), `ProgressRange` (1M/3M/6M/1Y/All/Custom), `ChartAxis` (label collision rule),
  `ProgressView`; Est. 1RM is the only strength metric (Top weight removed), Reps for unloaded bodyweight, Minutes for cardio.
- Other pieces unchanged since 4 Nov: resume logic (12 h), routines library (many routines, one active), smart workout (warm-ups, plates, loadable
  barbell snap), rest notification service, dark mode palette, Health Connect debug seeder (debug builds only).

## 4. Database (Room v13, schemas in `app/schemas/`, all migrations in `AppDatabase.MIGRATIONS`, each covered by `MigrationTest`)
Tables: `workout_logs`, `exercise_performances` (one row per set; a cardio log is one row), `readiness_history`, `master_exercises` (206 seeded:
184 strength + 22 cardio, plus custom), `exercise_swap_cache`, `saved_routines`, `user_profile` (single row), `body_measurements`.
Migrations since v8: 8->9 cardio (`trackingType`, `hasPool`, nullable `rirAchieved`, `durationSec`, `distanceMeters`, `effort`); 9->10 import
(`importSource`, `importBatchId` + index); 10->11 profile-v2 (BEGINNER->SOME, INTERMEDIATE->CONSISTENT; `dailyActivity`, `age`, `gender`);
11->12 beginner-effort (`rirSource`); 12->13 routine-folders (`routine_folders` table, nullable `saved_routines.folderId`, no FK). No destructive migration; the library is synced by name at every start, ids preserved.

## 5. Behaviour decisions (documented, do not "fix" without asking)
- Readiness: worst signal wins (RHR deviation vs 7-day baseline: <=3 % fresh, <=7 % moderate, >7 % fatigued; RIR delta: >=0, >=-1, < -1).
  No RHR = RIR-only. Not evaluated today = YELLOW. `consecutiveRedFlags` counts evaluations. Reasoning text regenerated from numbers.
- Why this weight (22 Nov, DC 30): every `OverloadRecommendation` carries a `PrescriptionReason` (`ReasonCode` + numbers + modifiers); `presentation/workout/ReasonText.kt`
  words it and the Workout callout expands to a "Based on" line. `rationale` is kept (existing tests) but the screen shows the reason. Today's "Up next" card is unchanged.
- Done as planned (23 Nov, DC 31): non-beginner untouched tick of a prescribed row = `RirSource.PLANNED` (TEXT column, no schema change), label
  "as planned". Excluded from prescription accuracy, `sessionRirDelta` and the session effort figure (so an all-PLANNED session gives readiness
  no RIR signal: Yellow "no data" unless heart rate or a check-in exists). Prescription inputs unchanged (reference set, bodyweight, history
  routine, calibration). Edits (row `touched` flag) save LOGGED; edit mode turns an edited PLANNED set into LOGGED.
- Overload: Green +2.5 to 5 % (BEGINNER tier 5.0 base; CONSISTENT = INTERMEDIATE tier, capped at 4.0 %); Yellow +1 rep if RIR target met else
  hold; Red -15 %; 2+ consecutive Reds deload (-20 % load, reps x0.7). Exception (22 Nov, DC 29): a simplified beginner's Red with no Red
  heart rate (check-in/effort only, `Assessment.redFromSelfReportOnly`) holds weight and reps, deload included (`prescribeBeginner(holdOnRed)`). Bodyweight progression is rep-based. Barbell results snap to loadable weights.
  Progression works from the REFERENCE SET of the previous session, not the last logged set: top weight (in-range sets win), lower-median
  reps of the sets at that weight, lowest known RIR (`referenceSet`, applied once in `PrescribeOverloadUseCase.compute`; the card's
  "previous" weight is the reference weight). Green never stalls on light weights: if rounding returns the same weight, add one rep (below
  the top of the range) or one 1.25 kg step with reps back to the range minimum (at the top). Added 17 Nov (progression-fix).
  Overshoot hold (17 Nov): Green holds weight and reps when the reference set's KNOWN RIR is more than 1.0 under target
  (`OVERSHOOT_HOLD_RIR_GAP`, strict; same gap as the set-adjust prompt); not applied to Yellow/Red, re-based, beginner or bodyweight-reps paths.
- Experience levels NEW / SOME / RETURNING / CONSISTENT (first three use the BEGINNER tier). NEW and SOME never see RIR (unless "Show RIR
  (advanced)"): rep-completion progression (`prescribeBeginner`) and an optional Easy / Good / Hard tap stored as RIR 3 / 2 / 0
  (`rirSource = EFFORT_TAP`). A "no data" Yellow does not freeze beginner progression.
- Cardio: duration (+ optional distance) and effort; excluded from all strength maths and PRs; at most one cardio item per day, 5-60 min,
  every day has strength work. The AI may plan cardio (minutes and effort only).
- Routine hard rules (editor and AI): 3-8 items per day, sets 1-5, reps 3-30, rep-range width 2-6, RIR 0-4 in 0.5 steps, name <= 40,
  day count = daysPerWeek for AI routines.
- Workout flex: remove an exercise mid-session (Undo if nothing logged); on Summary "Update routine" / "Keep original" when the day changed.
- Edit workout: finished workouts are edited in the Workout screen's edit mode; edits never change saved readiness rows.
- Token pruning, cache-first swaps, fail-closed guardrails, optional and lazy Health Connect, custom exercises never sent to the AI: see CLAUDE.md.
- AI failures: `NETWORK`, `TIMEOUT`, `RATE_LIMITED`, `AUTH`, `SERVER`, `INVALID_RESPONSE` (incl. `max_tokens` and `refusal`),
  `HALLUCINATED_EXERCISE`, `INVALID_ROUTINE_STRUCTURE`, `UNKNOWN`. Debug-only logging (`ClaudeAiClient` tag) shows status, stop_reason, usage
  and the first 500 characters of the reply; never the key, headers or request body.

## 6. What is built (screens)
Profile setup and hub (experience, goal, days, Gym / Home + equipment incl. cardio machines and pool, age, gender, daily activity; Import workout
history; How AutoFit uses AI; since profile-today-polish (24 Nov): identity header, TRAINING / DATA / APP sections, Sign out at the
bottom); Account (name, email, provider, Sign out, Delete account); Readiness (automatic, HC connect, "Based on", effort-only mode for beginners); Today (resume card, readiness,
Up next, week circles, insights, workouts-per-week chart, Body card, recent PBs); Routines (active + others, Generate with AI / Build my own /
Duplicate, routine home grid, editor with gentle reminders); Workout (sets, rest timers and notification, warm-ups, plates, swap sheet, cardio
block, remove exercise, Easy / Good / Hard for beginners); Summary (flex card, effort summary, completion animation); History (cards, calendar,
detail, edit workout, exercise progress with ranges); Body measurements; Import (preview, review with "Create all as custom" / "Skip all",
Apply pinned at the bottom, remove a batch); Settings (warm-ups, bar and plates, rest defaults, notifications, theme, Show RIR (advanced)).
Built before 4 Nov (details in their reports): routine builder, routine-home, gestures, swap-fix, restyle-a/b, HC seeder, bodyweight
progression, auto-readiness, navigation-history, dashboard-measurements, polish, multi-routine, resume-workout, exercise-library, smart-workout,
workout-refinements, loadable-weights, rest-notification, dark-mode, quality-tests.

## 7. Measured facts for the report
- Routine prompt v2: about 10,000 characters (the chars/4 estimate of ~2,500 tokens is too low). **Real API input for one generation: about
  7,500 tokens** (system prompt + payload + schema + structured-output overhead); output about 1,500 tokens for a 3-day routine. The pruned
  `recentWorkouts` part alone is about 300 tokens (NFR-02 is about this part). nfr-release will log real `usage` numbers.
- Routine bug of 12 Nov: with thinking on, the model used all 4096 tokens on a thinking block and returned no JSON (`stop_reason=max_tokens`).
  Fixed by disabling thinking for the routine call and raising `max_tokens` to 8192.
- Owner's Strong export: 6,200 rows, 462 workouts, 86 exercise names; after import-fix about 62 auto-match and 24 go to review.
- Health Connect passed with seeded data on 4 Nov (Green / Yellow / Red, deload, revoke degrades to RIR-only).

## 7b. Added 13 Nov (details in the reports)
- Demo mode (debug builds only): Settings scenarios Off / Green / Yellow / Red / Deload replace the RHR and effort INPUTS via the
  `ReadinessSignalOverride` port; the real maths runs; scenario preview table; banner; demo values never saved to readiness history.
- Build from history (local, no AI): New routine -> From my history; days from the most recent session of each picked workout name
  (last 56 days), fitted to the hard rules, reviewed in the editor. AI payload now keeps sets without RIR (imported, untapped beginner sets);
  `avgRir` is omitted when unknown. Measured: +166 input tokens with real imported history.
- Routine folders (DB v13) with collapsible two-column card grids, "My routines", move via menu or long-press drag and drop with Undo.
- Backup rules exclude the database and preferences from cloud backup (NFR-04). Release build with R8: 2.5 MB (debug 22.6 MB).
- UI: tab re-tap returns to the tab root; green "done" tokens (Today circles, weekly bars, calendar); generation progress bar with stages
  (an estimate); day sheet footer pinned; reminders card only in the editor.
- Long break (17 Nov, `long-break` spec): `PrescribeOverloadUseCase(daysSinceLast)`, whole calendar days since the previous COMPLETED session of that
  exercise. Green/Yellow: under 14 days unchanged; 14-27 hold weight and reps; 28+ reduce 10 % (constants `LAYOFF_*`). Red/deload unchanged (never
  stacked). Bodyweight reps hold from 14 days, never reduce. **Demo mode skips this rule** (`Assessment.isDemo`; the scenario preview never passes
  it), so demos show the readiness rules alone. Edit mode is not affected.

## 8. Known gaps and limitations (for the report)
1. Bodyweight progression is rep-based only; no progression to harder variations.
2. Health Connect verified with seeded data only, not a real wearable. Two workouts on one day share one readiness row.
3. Release builds carry no API key (api-proxy, 24 Nov); a debug APK has it only with `USE_DIRECT_KEY=true`, and the old key stays valid
   until the owner revokes it (proxy deploy step 8). Back during generation may still let the HTTP call finish (and be billed).
4. HTTP error mapping (429 / 529 / timeouts) is unit-tested only. One emulator (Pixel 8, API 37) for all instrumented tests.
5. Muscle groups are broad (Arms, Legs), so swap lists can mix them. Library lacks some gym staples (e.g. Chest Dip, Back Extension).
6. Imported custom exercises are never sent to the AI, so imported history only partly informs generation.
7. Repair calls, measured 12 Nov: prompt v2 needed a repair in 3 of 5 generations (8 calls for 5 taps) because soft rep ranges (8-15, 12-20) broke the hard width rule; after routine-prompt-v3, 0 of 6 (6 calls for 6 taps). Not a gap any more; keep as an evaluation result.
8. Rest notification uses the `specialUse` foreground-service type (Play Console declaration needed if published).
9. Dumbbells and machines keep 1.25 kg rounding; only barbells snap to loadable weights. A manual workout time cannot cross midnight.
10. The free-text "Anything to mention?" box was not built (it would add user text to the AI payload).
11. Drag and drop of routines does not auto-scroll near the screen edges (collapse folders to keep targets on screen).
12. The demo scenario preview copies the Workout screen's input wiring; a later change there must be mirrored.
13. Green "done" colour departs from the mockups' "colour only for readiness" rule (deliberate, owner decision 13 Nov).
14. History scrolling: 23 % janky frames in the debug build (release re-measure pending).

## 9. Design assets
Mockups `docs/design/ui-design-v3/` (11 SVG screens). Report screenshots go in `docs/screenshots/`, named after the mockup number, in light and dark.

## 10. How to continue in a new chat
Attach CLAUDE.md, this file and `docs/training-principles.md`. If the chat is linked to the laptop, it can read `docs/` and `docs/reports/`
itself (project folder `C:\Users\User\StudioProjects\AutoFit`). Put what to run FIRST in every answer; keep specs concise with an
"Owner emulator checklist" and say whether a schema change is expected.
