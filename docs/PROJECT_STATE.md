# AutoFit: project state and handoff

Last updated: 25 Nov 2026, after profile-today-polish (master `44f6940`). **If this file disagrees with the code, the code wins**; fix this file.
Rules for the coding agent: `CLAUDE.md` (the contract). Training rules: `docs/training-principles.md`. Each change has a `docs/<name>-spec.md`
and a `docs/reports/<name>-report.md`; the reports hold the details this file only summarises. Design changes: `docs/report/design-changes.md`
(DC 1-36). Defects: `docs/defects.md`. Spec queue: `docs/spec-queue.md`.

## 0. Status at a glance
- **Dates:** report cut-off **5 Dec 2026** (no new features after it; report, evidence and presentation only). Submission deadline
  **9 Dec 2026** (FYP Project II). The planned 21 Nov code freeze was replaced by the spec pipeline (CLAUDE.md section 9, from 22 Nov).
- Rubric: system 50, report 30, presentation 10, progress 10. AI use must be disclosed in the report (`docs/dev-log.md`).
- **Shipped and on master** (each with spec + report; up to routine-drag see section 6 and 7b): to 13 Nov everything through routine-drag
  (DB v13); 13-16 Nov final-audit, ai-evaluation (36/36 first-try pass), code-review (Fable) + review-fixes, report-pack, rep-range-clamp;
  17-18 Nov progression-fix, routine-editor-polish, set-weight-fill, readiness-history + readiness-screen-refresh, long-break, set-adjust,
  overshoot-hold, weight-steps, check-in (DB v14), check-in-access, prescription-accuracy (DB v15), plateau, starting-weight;
  22-24 Nov (spec pipeline) beginner-red-hold (+ ui), why-this-weight, workout-test-tags, maestro-smoke-suite, done-as-planned,
  roborazzi-screenshots, evidence-pack, ui-ux-review, post-deload, ui-polish-v2, **google-signin**, **api-proxy**, **profile-today-polish**.
- **Tests (25 Nov, code at `44f6940`):**
  - JVM unit: **1,747 tests, 0 failed** (`testDebugUnitTest`, JUnit XML, 160 classes), including the Roborazzi tests below.
  - Roborazzi (JVM, Robolectric 4.18.1, Roborazzi 1.79.0): 19 screens x light/dark = **38 screenshot tests**, 38 PNGs committed in
    `app/src/test/screenshots/`, verified on every `testDebugUnitTest`.
  - Instrumented (androidTest): **145 functional tests in 15 classes + 2 perf tests** (`com.autofit.perf`, run with `-Perf`). Last full
    functional run 128/128 (23 Nov, evidence-pack); the 17 added since (SignInFlowTest 5, AccountSectionTest 3, ProfileHubLayoutTest 4,
    UiPolishFlowTest 3, PostDeloadFlowTest 2) each passed via `scripts\fresh-test.ps1 -Class ...`. Re-run the full suite before the testing chapter.
  - Maestro: **20 flows** in `maestro/` (12 smoke + 8 spec flows) + 9 subflows in `maestro/common/`. Last results: smoke 12/12 one at a
    time (24 Nov, profile-today-polish build, which includes api-proxy); all 18 flows of that day passed from the signed-out state (google-signin).
  - Proxy Worker: 47 vitest tests (`backend/proxy/test/`).
  - Inventory: `docs/reports/test-inventory.md` (regenerated 23 Nov at 1,566 JVM + 128 instrumented + 15 flows; regenerate before the testing chapter).
- **Open owner actions:**
  1. Deploy the API proxy (`backend/proxy/README.md`, steps 1-7: new beta key + spend limit, KV namespaces, secret, deploy, testers, health
     check with a release APK), then step 9: update CLAUDE.md sections 4/5 (they still say the key ships in the APK). `hello@autofitmy.com` forwarding.
  2. Revoke the old **AutoFit-Dev** key in the Anthropic Console (README step 8; it shipped in earlier APKs and stays valid until revoked).
  3. Restrict the Firebase API key (Google Cloud console: Android app restriction for `com.autofitmy` + SHA-1, API restrictions).
  4. Run `scripts\backup-real.ps1` before installing the new package on Pixel_8 (`com.autofitmy` is a new app id: the old
     `com.autofit` install and its data are NOT carried over).
  5. Supervisor approvals: DC 34 (accounts, approval required), DC 35 and DC 36 (tell the supervisor); also confirm rows 6, 7, 8, 13, 14
     (`docs/meetings.md`, "Still to ask") and the "tell the supervisor" rows 20-22, 25-26, 29-33.
  6. Manual system tests (`docs/test-plan.md`, sections 2-6) and the release APK smoke test.
- **Open defect:** ROT-01 (rotating during a workout returns to Today and drops typed, unticked values; `docs/defects.md`). Fix spec
  `rotation-keeps-input` is `needs-spec` (queue row 12); `maestro/smoke-rotation.yaml` asserts the current reset until then.
- **Remaining specs (queue):** adherence-review (approved, not built; its gate "api-proxy shipped" is now met, but it calls the AI, so it
  is only testable once the proxy is deployed or with `USE_DIRECT_KEY`); rotation-keeps-input (needs spec); exercise-guidance (DC 28,
  planned; `app/src/main/assets/exercise_guides.json` is drafted but untracked and not used by the code). Anything not shipped by 5 Dec goes
  to future work in the report.
- **Cut to future work:** circles (owner decision 25 Nov; queue row 5 "future work"). Not built; describe it under future work in the report.
- **Other to-dos:** report (architecture and readiness diagrams in `docs/report/diagrams.md`, testing chapter from the ch5 notes in
  `docs/report/ch5-notes/`, light and dark screenshots); GitHub v1.0.0 private repo (secret scan first, never commit `local.properties`);
  `docs/dev-log.md` and `docs/meetings.md`.

## 1. What AutoFit is
Android FYP app (Kotlin, Jetpack Compose, Room, Health Connect, Claude API via a proxy, Firebase Auth). The user signs in (Google or email and
password), sets a profile, and gets a weekly routine; every session is then autoregulated: progressive overload from local maths, readiness
flags (Green / Yellow / Red) from resting heart rate, RIR or effort, and an optional daily check-in.

**Hybrid boundary (never blur):** local Kotlin does all arithmetic, readiness and load prescription (works offline). The cloud AI does ONLY
(a) routine generation (structure: split, exercises, sets, rep range, target RIR, cardio minutes and effort), (b) swap suggestions (it picks one of
the locally chosen candidates), and (c) a bounded adherence revision (approved, not built). It never computes or receives weights for
prescription. The proxy forwards requests unchanged and adds no AI logic, maths or data (DC 35). Signing in uploads no training data (DC 34).

## 2. Stack, build and workflow
- AGP 9.3.3 with built-in Kotlin 2.2.10 (no `kotlin-android`, no kapt; KSP). Room 2.8.5, Compose BOM 2026.09.00, Navigation 2.10.2, Health
  Connect 1.1.0, OkHttp 4.12.0, kotlinx-serialization 1.9.0, Firebase BoM 34.19.0 (Auth), Credential Manager 1.6.0, googleid 1.2.0,
  google-services 4.6.0. minSdk 26, targetSdk 36, compileSdk 37, Java 17. Versions are declared in `app/build.gradle.kts` (the version
  catalog's room / navigation / serialization entries are not the ones used). Test-only: room-testing, androidx.test runner/core 1.7.0,
  coroutines-test, espresso 3.7.0 (3.6.1 crashes on API 37), Robolectric 4.18.1, Roborazzi 1.79.0.
- **Package:** `applicationId = "com.autofitmy"` (google-signin, 24 Nov; Firebase is registered under it). The Kotlin `namespace` (R,
  BuildConfig, source packages) stays `com.autofit`. Instrumented runner: `com.autofitmy.test`.
- Windows, project root: `.\gradlew.bat assembleDebug`, `.\gradlew.bat testDebugUnitTest`. Instrumented: `scripts\fresh-test.ps1`
  (`-Class A,B`, `-Perf`, `-NoBuild`) on the AutoFit_Fresh AVD only. **Never a Gradle `connected*` task** (it uninstalls the app and wipes
  emulator data). Pixel_8 holds the owner's real data: back up with `scripts\backup-real.ps1`, never drive it. Emulators are addressed by AVD
  name, never by serial. `adb` is not on PATH by default: `$env:Path += ";$env:LOCALAPPDATA\Android\Sdk\platform-tools"`.
- **AI calls (api-proxy, 24 Nov):** the app calls the Cloudflare Worker `backend/proxy/` at `AI_BASE_URL` (default
  `https://api.autofitmy.com`) with the user's Firebase ID token; the Worker checks the token, the closed-beta tester list, the model and body
  limits and a monthly budget, then adds the Anthropic key server-side. Release builds contain NO key (release APK: 0 x `sk-ant-`). `CLAUDE_API_KEY`
  in `local.properties` (gitignored) is compiled in only for a debug build that also sets `USE_DIRECT_KEY=true` (owner testing, evaluation).
  Model strings in `ClaudeAiClient.kt` are owner-maintained. `docs/private/` (owner's Strong CSV) is gitignored and never read by Claude Code.
  **Not deployed yet** (owner action 1): until then, AI features need a direct-key debug build.
- **Workflow (since 22 Nov):** specs follow `docs/spec-template.md` and run through `/ship-spec` (or `/run-queue`, the autopilot) on a
  `spec/<name>` branch: preflight, plan, failing tests, build, verify (build, unit, androidTest via fresh-test, Maestro via the
  `maestro-tester` agent), `spec-reviewer` agent, report + ch5 note, ship card. Commits only on `spec/*` branches; the owner merges
  (ff-only) and pushes. A guard hook (`scripts/hooks/guard.ps1`) blocks commits on master, pushes and adb on other emulators.
- Commit history caveat: until 12 Nov the app code since quality-tests was uncommitted (only docs were); commit `d075bab` holds all of it at once.

## 3. Architecture
Clean Architecture + MVVM + Repository, manual DI in `AutoFitApplication`.
- `domain/` pure Kotlin (models, use cases, ports, validators); `data/` Room, repositories, mappers, Health Connect, AI client and DTOs,
  Firebase auth; `presentation/` Compose screens + ViewModels exposing `StateFlow`. Data enums map to domain enums with exhaustive `when`
  (never `valueOf`). All tunable numbers in `domain/common/AutoFitConstants.kt` (including every number in the routine prompt).
- **Sign-in gate (google-signin, DC 34):** `presentation/auth/AuthGateHost` wraps the whole app shell. `domain/auth/AuthGate.kt`
  (`authGate`, `decideStart`): signed out -> Sign in (Google via Credential Manager, or email and password; Create account with the rule
  "At least 8 characters, including a number."; Forgot password); unverified password account -> Verify your email (Resend, 60 s cooldown);
  otherwise the app, and a first run still goes to profile setup. Profile > Account: Sign out, Delete account (re-auth when Firebase asks;
  "Erase data on this phone" off by default). Debug builds have a fake-user switch for tests and Maestro.
- **AI generation path:** `RoutinePayloadBuilder` (profile incl. experienceDescription, trainingLocation, age, gender, dailyActivity; last two
  completed workouts compressed; `allowedExercises` and `allowedCardio`, equipment-filtered, never custom) -> `ClaudeAiClient` (system prompt
  `data/ai/prompt/RoutinePrompt.kt`; structured outputs via `output_config.format` with the schema from `RoutineSchema.kt`, exercise names as
  an enum; thinking disabled; `max_tokens` 8192; anthropic-version 2023-06-01, no beta header; one retry without the enum on HTTP 400 "Schema
  is too complex") -> `AiTransport` (Proxy by default, one forced token refresh on a proxy 401; Direct only with `USE_DIRECT_KEY`) -> DTO
  parse -> `validateRoutineStructure` (hard rules [H]) -> master-list + allowed-list guardrail. A structure failure gets ONE repair call with a
  note ("Day count was 6, must be 4."); hallucinated names, network errors and unreadable answers are never retried. Soft targets [S] only
  produce the "A few gentle reminders" card (routine editor).
- **Swap path:** `selectSwapCandidates` (same muscle group, equipment-available, not already in the workout, ranked) -> cache-first
  (`ExerciseSwapCacheDao`) -> AI picks one (`max_tokens` 4096, no `output_config`) -> validated -> cached. Swaps away from custom exercises are local.
- **Import:** `domain/importing/` (RFC 4180 parser, `buildImportPlan`, `resolveImport`, `matchStrongName`: exact -> "<Movement> (<Equipment>)" ->
  alias table, never fuzzy; "Assisted" matches exactly only). Imported workouts are completed, `routineId = null`, tagged `importSource` /
  `importBatchId`, removable per batch (also removes the unused custom exercises it created). Strong RPE becomes RIR with `rirSource = IMPORTED_RPE`.
- **History / progress:** `HistoryMath` (Epley e1RM, PRs), `ProgressRange` (1M/3M/6M/1Y/All/Custom), `ChartAxis` (label collision rule),
  `ProgressView`; Est. 1RM is the only strength metric, Reps for unloaded bodyweight, Minutes for cardio. `PrescriptionAccuracy`
  (HIT / EASY / MISS card), `Plateau` (stalled note).
- Other pieces: resume logic (12 h), routines library (many routines, one active, folders), smart workout (warm-ups, plates, loadable barbell
  snap, weight steps per equipment), rest notification service, dark mode palette, Health Connect debug seeder and demo mode (debug builds only),
  TestTags on interactive UI (`presentation/common/TestTags.kt`).

## 4. Database (Room v15, schemas in `app/schemas/`, all migrations in `AppDatabase.MIGRATIONS`, each covered by `MigrationTest`)
Tables: `workout_logs`, `exercise_performances` (one row per set; a cardio log is one row), `readiness_history`, `master_exercises` (206 seeded:
184 strength + 22 cardio, plus custom), `exercise_swap_cache`, `saved_routines`, `user_profile` (single row), `body_measurements`, `routine_folders`.
Migrations since v8: 8->9 cardio (`trackingType`, `hasPool`, nullable `rirAchieved`, `durationSec`, `distanceMeters`, `effort`); 9->10 import
(`importSource`, `importBatchId` + index); 10->11 profile-v2 (BEGINNER->SOME, INTERMEDIATE->CONSISTENT; `dailyActivity`, `age`, `gender`);
11->12 beginner-effort (`rirSource`); 12->13 routine-folders (`routine_folders` table, nullable `saved_routines.folderId`, no FK); 13->14 check-in
(`readiness_history.checkIn`); 14->15 prescription-accuracy (`exercise_performances.prescribedWeightKg`, `prescribedReps`). No destructive
migration; the library is synced by name at every start, ids preserved. Accounts live in Firebase only; no account data in Room.
Since 22 Nov no schema change (PLANNED is a new value in the existing TEXT `rirSource` column).

## 5. Behaviour decisions (documented, do not "fix" without asking)
- Readiness: worst signal wins (RHR deviation vs 7-day baseline: <=3 % fresh, <=7 % moderate, >7 % fatigued; RIR delta: >=0, >=-1, < -1;
  daily check-in Fresh / A bit tired / Run down = Green / Yellow / Red, skipped = no signal, never sent to the AI; DC 23).
  No RHR = RIR-only. Not evaluated today = YELLOW. `consecutiveRedFlags` counts evaluations. Reasoning text regenerated from numbers.
- Why this weight (22 Nov, DC 30): every `OverloadRecommendation` carries a `PrescriptionReason` (`ReasonCode` + numbers + modifiers); `presentation/workout/ReasonText.kt`
  words it and the Workout callout expands to a "Based on" line. `rationale` is kept (existing tests) but the screen shows the reason.
- Done as planned (23 Nov, DC 31): non-beginner untouched tick of a prescribed row = `RirSource.PLANNED` (TEXT column, no schema change), label
  "as planned". Excluded from prescription accuracy, `sessionRirDelta` and the session effort figure (so an all-PLANNED session gives readiness
  no RIR signal: Yellow "no data" unless heart rate or a check-in exists). Prescription inputs unchanged (reference set, bodyweight, history
  routine, calibration). Edits (row `touched` flag) save LOGGED; edit mode turns an edited PLANNED set into LOGGED.
- Overload: Green +2.5 to 5 % (BEGINNER tier 5.0 base; CONSISTENT = INTERMEDIATE tier, capped at 4.0 %); Yellow +1 rep if RIR target met else
  hold; Red -15 %; 2+ consecutive Reds deload (-20 % load, reps x0.7). Exception (22 Nov, DC 29): a simplified beginner's Red with no Red
  heart rate (check-in/effort only, `Assessment.redFromSelfReportOnly`) holds weight and reps, deload included (`prescribeBeginner(holdOnRed)`).
  Bodyweight progression is rep-based. Barbell results snap to loadable weights; dumbbell and machine steps are settings (DC 22).
  Progression works from the REFERENCE SET of the previous session, not the last logged set: top weight (in-range sets win), lower-median
  reps of the sets at that weight, lowest known RIR (`referenceSet`, applied once in `PrescribeOverloadUseCase.compute`; the card's
  "previous" weight is the reference weight). Green never stalls on light weights: if rounding returns the same weight, add one rep (below
  the top of the range) or one 1.25 kg step with reps back to the range minimum (at the top). Added 17 Nov (progression-fix).
  Overshoot hold (17 Nov, DC 21): Green holds weight and reps when the reference set's KNOWN RIR is more than 1.0 under target
  (`OVERSHOOT_HOLD_RIR_GAP`, strict; same gap as the set-adjust prompt); not applied to Yellow/Red, re-based, beginner or bodyweight-reps paths.
  Post-deload (23 Nov, DC 32): the session after a deload uses the last non-deload session as its reference.
- Added 17-18 Nov (DC 20, 24-26): in-session set adjust (suggest -5 % / +2.5 % for the remaining sets, Apply / Dismiss, never automatic);
  prescription accuracy (prescribed weight and reps stored per set, HIT / EASY / MISS) and Green calibration (+1 % after two all-easy sessions,
  hold after two half-missed); plateau note (Swap / Not now, prescriptions unchanged); starting-weight suggestion from related lifts with a Use
  button (never prefilled without a tap; first-time exercises still have no auto-computed weight).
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
  `HALLUCINATED_EXERCISE`, `INVALID_ROUTINE_STRUCTURE`, `NOT_A_TESTER`, `MONTHLY_LIMIT` (proxy refusals, own wording), `UNKNOWN`. Debug-only
  logging (`ClaudeAiClient` tag) shows status, stop_reason, usage and the first 500 characters of the reply; never the key, token, headers or
  request body.

## 6. What is built (screens)
Sign-in gate (Sign in with Google or email, Create account, Forgot password, Verify your email); Profile setup and hub (since
profile-today-polish, 24 Nov: identity header -> Account, TRAINING / DATA / APP sections, Sign out at the bottom; Edit profile with experience,
goal, days, Gym / Home + equipment incl. cardio machines and pool, age, gender, daily activity; Import workout history; How AutoFit uses AI);
Account (name, email, provider, Sign out, Delete account); Readiness (automatic, HC connect, check-in, "Based on", Recent readiness,
effort-only mode for beginners); Today (resume card, readiness with check-in, Up next, week circles, insight cards with icons, workouts-per-week
chart, Body card, recent PBs); Routines (active + others in folders, Generate with AI / Build my own / From my history / Duplicate, routine
home grid, editor with gentle reminders and day drag); Workout (sets, why-this-weight reason and "Based on", rest timers and notification,
warm-ups, plates, set adjust, plateau note, starting-weight suggestion, swap sheet, cardio block, remove exercise, Easy / Good / Hard for
beginners); Summary (flex card, effort summary, completion animation); History (cards, calendar, detail, edit workout, prescription accuracy,
exercise progress with ranges); Exercise library (detail, create custom exercise); Body measurements; Import (preview, review with "Create
all as custom" / "Skip all", Apply pinned at the bottom, remove a batch); Settings (warm-ups, bar and plates, weight steps, rest defaults,
notifications, check-in question, theme, Show RIR (advanced), demo mode in debug builds).
Built before 4 Nov (details in their reports): routine builder, routine-home, gestures, swap-fix, restyle-a/b, HC seeder, bodyweight
progression, auto-readiness, navigation-history, dashboard-measurements, polish, multi-routine, resume-workout, exercise-library, smart-workout,
workout-refinements, loadable-weights, rest-notification, dark-mode, quality-tests.

## 7. Measured facts for the report
- Routine prompt v2: about 10,000 characters (the chars/4 estimate of ~2,500 tokens is too low). **Real API input for one generation: about
  7,500 tokens** (system prompt + payload + schema + structured-output overhead); output about 1,500 tokens for a 3-day routine. The pruned
  `recentWorkouts` part alone is about 300 tokens (NFR-02 is about this part). Real `usage` numbers: `docs/reports/nfr-evidence.md`.
- Routine bug of 12 Nov: with thinking on, the model used all 4096 tokens on a thinking block and returned no JSON (`stop_reason=max_tokens`).
  Fixed by disabling thinking for the routine call and raising `max_tokens` to 8192.
- AI evaluation (13 Nov): 36/36 generations passed first try (`docs/reports/ai-evaluation-results.md`).
- Owner's Strong export: 6,200 rows, 462 workouts, 86 exercise names; after import-fix about 62 auto-match and 24 go to review.
- Health Connect passed with seeded data on 4 Nov (Green / Yellow / Red, deload, revoke degrades to RIR-only).
- Perf (`docs/reports/perf-results.md`, debug build, AutoFit_Fresh API 37, 23 Nov): cold start median 2,613 ms, History jank 44.5 % on a
  memory-starved host (13 Nov: 23.1 %; not like for like); release APK (R8, unsigned) 2.58 MB, debug 22.95 MB.

## 7b. Added 13 Nov (details in the reports)
- Demo mode (debug builds only): Settings scenarios Off / Green / Yellow / Red / Deload replace the RHR and effort INPUTS via the
  `ReadinessSignalOverride` port; the real maths runs; scenario preview table; banner; demo values never saved to readiness history.
- Build from history (local, no AI): New routine -> From my history; days from the most recent session of each picked workout name
  (last 56 days), fitted to the hard rules, reviewed in the editor. AI payload now keeps sets without RIR (imported, untapped beginner sets);
  `avgRir` is omitted when unknown. Measured: +166 input tokens with real imported history.
- Routine folders (DB v13) with collapsible two-column card grids, "My routines", move via menu or long-press drag and drop with Undo.
- Backup rules exclude the database and preferences from cloud backup (NFR-04).
- UI: tab re-tap returns to the tab root; green "done" tokens (Today circles, weekly bars, calendar); generation progress bar with stages
  (an estimate); day sheet footer pinned; reminders card only in the editor.
- Long break (17 Nov, `long-break` spec): `PrescribeOverloadUseCase(daysSinceLast)`, whole calendar days since the previous COMPLETED session of that
  exercise. Green/Yellow: under 14 days unchanged; 14-27 hold weight and reps; 28+ reduce 10 % (constants `LAYOFF_*`). Red/deload unchanged (never
  stacked). Bodyweight reps hold from 14 days, never reduce. **Demo mode skips this rule** (`Assessment.isDemo`; the scenario preview never passes
  it), so demos show the readiness rules alone. Edit mode is not affected.

## 8. Known gaps and limitations (for the report)
1. Bodyweight progression is rep-based only; no progression to harder variations.
2. Health Connect verified with seeded data only, not a real wearable. Two workouts on one day share one readiness row.
3. Release builds carry no API key (api-proxy, 24 Nov), but the proxy is not deployed yet and the old AutoFit-Dev key stays valid until the
   owner revokes it (README step 8). A debug APK has a key only with `USE_DIRECT_KEY=true`. Back during generation may still let the HTTP call
   finish (and be billed).
4. HTTP error mapping (429 / 529 / timeouts) is unit-tested only. All instrumented and Maestro runs use one AVD (AutoFit_Fresh, API 37).
5. Muscle groups are broad (Arms, Legs), so swap lists can mix them. Library lacks some gym staples (e.g. Chest Dip, Back Extension).
6. Imported custom exercises are never sent to the AI, so imported history only partly informs generation.
7. Repair calls, measured 12 Nov: prompt v2 needed a repair in 3 of 5 generations (8 calls for 5 taps) because soft rep ranges (8-15, 12-20) broke the hard width rule; after routine-prompt-v3, 0 of 6 (6 calls for 6 taps). Not a gap any more; keep as an evaluation result.
8. Rest notification uses the `specialUse` foreground-service type (Play Console declaration needed if published).
9. Dumbbells and machines round to their step setting (default 1.25 kg); only barbells snap to loadable weights. A manual workout time cannot cross midnight.
10. The free-text "Anything to mention?" box was not built (it would add user text to the AI payload).
11. Drag and drop of routines does not auto-scroll near the screen edges (collapse folders to keep targets on screen).
12. The demo scenario preview copies the Workout screen's input wiring; a later change there must be mirrored.
13. Green "done" colour departs from the mockups' "colour only for readiness" rule (deliberate, owner decision 13 Nov).
14. History scrolling: 44.5 % janky frames in the debug build on 23 Nov (23 % on 13 Nov; host memory differed); release re-measure pending.
15. ROT-01 (open): rotation during a workout drops typed, unticked values (see section 0).
16. Plateau detection does not exclude Red and deload sessions (DC 25).

## 9. Design assets
Mockups `docs/design/ui-design-v3/` (11 SVG screens). Report screenshots go in `docs/screenshots/`, named after the mockup number, in light and dark.
Roborazzi images (`app/src/test/screenshots/`, 19 screens light + dark) and UI review screenshots (`docs/reports/screens/`) can be reused.

## 10. How to continue in a new chat
Attach CLAUDE.md, this file and `docs/training-principles.md`. If the chat is linked to the laptop, it can read `docs/` and `docs/reports/`
itself (project folder `C:\Users\User\StudioProjects\AutoFit`). Put what to run FIRST in every answer; new specs follow `docs/spec-template.md`
(with an "Owner emulator checklist" and whether a schema change is expected) and go into `docs/spec-queue.md`.
