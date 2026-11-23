# AutoFit: core rules

AutoFit is an Android app (Kotlin, Jetpack Compose, Room, Health Connect) for automated progressive overload
and autoregulation. It is a university Final Year Project. Prefer clear, explainable code over clever code.

## 1. Hybrid architecture (never blur this boundary)

- LOCAL (Kotlin + Room, works offline): progressive overload math, readiness flags (Green/Yellow/Red),
  RIR evaluation, RHR baseline deviation, fatigue streaks.
- CLOUD AI (Claude API): ONLY (a) routine generation, (b) exercise substitution suggestions, and
  (c) adherence-based routine revision, **approved, not built yet**: proposing an EASIER version of the current routine's STRUCTURE
  (remove exercises, fewer sets, at most one day fewer) within limits computed locally. The phone measures
  adherence, decides whether a revision is needed, sets the limits, validates the proposal and the user
  must accept it. Training principles live in `docs/training-principles.md`.
- The cloud AI must NEVER do arithmetic, load prescription, readiness decisions or session-level
  autoregulation (weights, reps per session, deloads). It never receives or returns weights for prescription.
- The AI's routine STRUCTURE (rep range, target RIR, sets) bounds the local maths indirectly (rep targets stay in the
  range, the RIR delta is measured against the target); every value is range-checked locally before it is saved.
- If a change would move math into the cloud path, or route natural-language work through local math, stop and ask.

## 2. Layering (Clean Architecture + MVVM + Repository)

- `domain/`: pure Kotlin only. NO android.*, androidx.*, Room, OkHttp or Health Connect imports.
  Contains models, use cases, repository INTERFACES, validators.
- `data/`: Room entities/DAOs, repository implementations, mappers, Health Connect, AI client, DTOs.
  Data depends on domain, never the reverse.
- `presentation/`: Compose screens + ViewModels exposing `StateFlow<UiState>`.
  ViewModels depend on domain interfaces only, never on DAOs or the AI client directly.
- Data-layer enums (e.g. `ReadinessFlagDb`) stay separate from domain enums (`ReadinessLevel`).
  Convert with exhaustive `when` mappers in `data/mapper/`, never with `valueOf(name)`.
- DI is manual, wired in `AutoFitApplication`. Do not introduce Hilt/Koin unless asked.

## 3. Non-negotiable behaviours

1. TOKEN PRUNING: payloads are minimal and per job. Generation: profile metadata + the LAST TWO COMPLETED
   workouts compressed per exercise (name, top weight, rep range, average RIR, set count; no day name, no date) + allowed names; the only
   workout-history read path for it is `WorkoutRepository.getRecentCompletedWorkouts(limit = 2)`.
   Swap: profile metadata + current exercise + candidate names (no history).
   Adherence revision (**approved, not built yet**): profile metadata + the CURRENT routine + a locally computed 7-day adherence summary
   (per day planned/done, per exercise planned sets / done sets / times skipped) + the limits. No weights,
   no dates beyond the week, no per-set rows. Never send full history, heart rate, readiness rows,
   measurements, custom exercise names or free text. Do not add a "get all history" path for AI use.
2. CACHE-FIRST SWAPS: check `ExerciseSwapCacheDao` BEFORE any network call. Call the AI only on a cache miss.
   Persist a swap only AFTER it passes master-list validation.
3. HALLUCINATION GUARDRAIL: every exercise name returned by the AI is validated against the Room
   `master_exercises` table (case-insensitive). Validation is FAIL-CLOSED: if any exercise in a generated
   routine is unknown, reject the whole routine (`AiFailureReason.HALLUCINATED_EXERCISE`). Never silently
   drop or auto-correct one entry.
4. SCHEMA-ENFORCED JSON: AI responses must parse into the DTOs in `data/ai/dto/`. Malformed output is
   `INVALID_RESPONSE`, never partially accepted.
5. HEALTH CONNECT IS OPTIONAL: missing app, ungranted permission or query failure must degrade to
   RIR-only readiness (empty baseline, null today RHR). Never crash, never block the app.
   Permission is requested LAZILY from the readiness screen or the Today card, on user tap, never on app start.
6. UNEVALUATED READINESS DEFAULTS TO YELLOW (maintain), never GREEN.
7. A swapped exercise never inherits the old exercise's target weight; recompute from its own history.
8. ADHERENCE REVISIONS ARE BOUNDED AND FAIL-CLOSED (**approved, not built yet**): a proposed revision must pass the local diff guardrail
   (only exercises from the current routine, each kept exercise's sets equal or one fewer, rep range unchanged,
   target RIR equal or +0.5, weekly sets within the local limits, days equal or one fewer, every muscle group kept)
   plus all routine structure checks; otherwise it is rejected whole and the phone-only fallback is used.
   A revision never adds volume, and it is saved as a NEW routine only when the user taps "Use new".
9. ROUTINE STRUCTURE CHECKS: every AI routine passes the hard rules in `docs/training-principles.md`
   (marked [H]); a failure rejects the whole routine. Soft targets ([S]) only produce gentle reminders.

## 4. Documented design decisions (do not "fix" these without asking)

- Readiness fusion is worst-signal-wins across RHR deviation and RIR delta.
- Green progression is 2.5% to 5%. Intermediate lifters top out at 4.0% by design (RIR surplus bonus is capped).
  Beginners start at 5.0%.
- Red: one flag = -15% load; two or more consecutive red flags = deload (-20% load, 70% volume).
  Exception (22 Nov): for beginners in simplified mode, a Red with no Red heart-rate reading (check-in or
  effort only) holds weight and reps instead of cutting, deload included; the flag and streak are saved as Red. The long-break rule applies to that
  hold as on Yellow.
  The session after a deload uses the last non-deload session as its reference (23 Nov).
- Every prescription carries a ReasonCode; wording lives in presentation/ReasonText.kt. `rationale` is kept for existing tests; the screen shows the reason.
- `consecutiveRedFlags` counts consecutive EVALUATIONS, not strictly consecutive calendar days. Intentional.
- Readiness `reasoning` text is regenerated from stored numbers on read, not persisted verbatim. Intentional.
- First-time exercises have no auto-computed weight; the user enters a starting weight manually.
- Beginners (experience NEW / SOME, unless "Show RIR (advanced)" is on) never see or enter RIR. They progress by rep
  completion (`prescribeBeginner`); an optional Easy/Good/Hard tap is stored as estimated RIR (`rirSource = EFFORT_TAP`).
  A Yellow that comes only from "no data" does not freeze beginner progression. Other levels are unchanged.
- Done as planned (23 Nov, DC 31): a non-beginner ticking a prescribed row with weight, reps and the prefilled RIR all untouched saves
  `rirSource = PLANNED` (assumed RIR, label "as planned"). Accuracy, the session RIR delta and the effort figure skip PLANNED; prescription
  inputs (reference set, bodyweight, calibration) still read it. Any edit (a `touched` flag, not a text compare) saves LOGGED.
- Cardio is tracked as duration (+ optional distance) and effort; it is excluded from all strength maths.
- Finished workouts can be edited in the Workout screen's edit mode; edits never change saved readiness rows.
- The Claude API key ships in the APK via BuildConfig. Accepted FYP trade-off; keep it noted in the report.
- All tunable thresholds live in `domain/common/AutoFitConstants.kt`. Change numbers there only.

## 5. Build and tooling facts

- Android Gradle Plugin 9 has BUILT-IN Kotlin: do NOT add the `kotlin-android` plugin. Do NOT use kapt; use KSP.
- Room uses KSP (`ksp(...)`), schema export to `app/schemas`.
- minSdk is 26 (required by Health Connect), so `java.time` works without desugaring.
- The Claude API key comes from `local.properties` (`CLAUDE_API_KEY=...`) via `BuildConfig.CLAUDE_API_KEY`.
  NEVER hardcode a key, never print it, never commit `local.properties`.
- Do not change the model strings in `ClaudeAiClient.kt`; the owner maintains them.
- Windows commands (run from the project root):
    - Build: `.\gradlew.bat assembleDebug`
    - Unit tests: `.\gradlew.bat testDebugUnitTest`
    - Clean: `.\gradlew.bat clean`
    - Instrumented tests: NEVER use `connectedDebugAndroidTest` (or any Gradle `connected*` task): it uninstalls the
      app and wipes the owner's emulator data. Use `scripts\fresh-test.ps1` (AutoFit_Fresh only, by AVD name). Perf tests
      (`com.autofit.perf`) run separately with `-Perf`. Real-data backups only with `scripts\backup-real.ps1`. Never address
      an emulator by serial number.

## 6. Coding standards

- Idiomatic Kotlin: `val` over `var`, immutable data classes, sealed types for results/state, no `!!`.
- Coroutines + Flow. Suspend functions in repositories; `viewModelScope` in ViewModels.
- Compose: state hoisting, `collectAsStateWithLifecycle()`, small stateless composables, previews where cheap.
- Domain code must stay unit-testable on plain JVM with fake repositories. Add or update tests when
  changing domain logic. Never delete a failing test to make the build pass; fix the cause or ask.
- Keep comments short and explain WHY, especially at the guardrail/caching/pruning enforcement points.
- New interactive UI gets a TestTags id (`presentation/common/TestTags.kt`).

## 7. How to work

- Make the smallest change that fixes the problem. Do not refactor unrelated files.
- After edits, run the build and unit tests and report the real results. Do not claim success without running them.
- If a requirement here conflicts with a request, say so and ask before proceeding.
- For Compose, Room, Firebase, Health Connect or Ktor APIs, check current docs with Context7 (MCP `context7`) before writing code.
- Device tools (Android CLI, Maestro MCP, any adb-based tool) may only create, run or drive the AutoFit_Fresh emulator.
  Before a Maestro run, make sure AutoFit_Fresh is the ONLY running emulator (`adb devices`); if Pixel_8 (real data) is running, STOP and ask.
  Never wipe, reinstall, `pm clear` or drive the real-data emulator; never use Gradle connected* tasks.
- Maestro flows live in `maestro/<spec-name>.yaml`; a spec's owner checklist is delivered as a flow that passes on AutoFit_Fresh.
- Emulators are identified by AVD NAME, never by serial: serials (emulator-5554, -5556) depend on start order and change.
  Before any Maestro run, check `adb devices` shows exactly one emulator and `adb -s <serial> emu avd name` says AutoFit_Fresh.
- Maestro flows never use `clearState`, `clearKeychain`, `pm clear` or uninstall. They start from the app's current state on
  AutoFit_Fresh; any setup (profile, routine, sessions) is done by flow steps in the UI. Routines are built manually, never with
  AI generation (it calls the billed Claude API).
- Firebase plugin: read-only checks are fine; deploying rules or changing Auth settings needs the owner's OK in the chat first.

## 8. Test edits during a spec

Pre-approved (make the edit, then list each one in the report under "Pre-approved test edits" with file, line and a one-line reason):
- MigrationTest: adding the new version to the migration chain or the expected latest version when the spec bumps the Room version.
- A fixture or test that contradicts itself or the current code for reasons unrelated to the spec's behaviour (wrong constant copied, stale id).
- Signature-only changes: a renamed or added parameter, a moved import, a constructor gaining a dependency the spec adds.
- An assertion on UI text or a message that the spec explicitly replaces (quote the spec line in the report).

STOP and ask (do not edit) when an existing assertion about BEHAVIOUR would change: a number, a decision, an ordering, a flag, a
saved value, or a test being removed or skipped.
Exception, overnight runs only: `/ship-spec` OVERNIGHT AUTO-DECIDE may change a behaviour assertion or saved value on the spec branch
(owner approval 22 Nov), logged under "Auto-decided changes" in the report; removing or skipping a test is still never allowed.

Bug-fix specs: first add a regression test that FAILS on the current code, show that failure in the report, then fix.

Definition of done for every spec: build + unit tests pass, the spec's androidTest passes via fresh-test, and the report has a
"Write-up" section: a draft design-changes.md section for behaviour or design changes, or a draft row for docs/defects.md for a bug fix.

## 9. Spec pipeline (22 Nov)

- Queue: `docs/spec-queue.md`. One spec: `/ship-spec docs/<name>-spec.md`. Whole queue: `/run-queue`. Quick path: `/implement-spec`.
- Stages: preflight (`scripts\preflight.ps1`) → branch `spec/<name>` → plan → failing tests → build with commits per green part →
  verify (build, unit, androidTest via fresh-test, `maestro-tester` subagent) → `spec-reviewer` subagent → fix loop (max 2 rounds,
  else STOP with a draft follow-up spec) → report + `docs/report/ch5-notes/<name>.md` → ship card.
- Commits only on `spec/*` branches. Never commit on master, never merge, never push: the owner merges from the ship card.
- Definition of done: every verify gate green with real output in the report, reviewer CLEAN (or findings fixed), report and
  ch5 note written, queue row updated.
- New specs follow `docs/spec-template.md`.
