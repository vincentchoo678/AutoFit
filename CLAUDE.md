# AutoFit: core rules

AutoFit is an Android app (Kotlin, Jetpack Compose, Room, Health Connect) for automated progressive overload
and autoregulation. It is a university Final Year Project. Prefer clear, explainable code over clever code.

## 1. Hybrid architecture (never blur this boundary)

- LOCAL (Kotlin + Room, works offline): progressive overload math, readiness flags (Green/Yellow/Red),
  RIR evaluation, RHR baseline deviation, fatigue streaks.
- CLOUD AI (Claude API): ONLY (a) initial routine generation and (b) exercise substitution suggestions.
- The cloud AI must NEVER do arithmetic, autoregulation, load prescription or readiness decisions.
- If a change would move math into the cloud path, or route natural-language work through local math, stop and ask.

## 2. Layering (Clean Architecture + MVVM + Repository)~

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

1. TOKEN PRUNING: any payload sent to the cloud contains ONLY profile metadata + the LAST TWO COMPLETED
   workouts, compressed per exercise (top weight, rep range, avg RIR, set count). Never send full history.
   The only workout-history read path for the AI is `WorkoutRepository.getRecentCompletedWorkouts(limit = 2)`.
   Do not add a "get all history" path for AI use.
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
   Permission is requested LAZILY from the readiness screen on user tap, never on app start.
6. UNEVALUATED READINESS DEFAULTS TO YELLOW (maintain), never GREEN.
7. A swapped exercise never inherits the old exercise's target weight; recompute from its own history.

## 4. Documented design decisions (do not "fix" these without asking)

- Readiness fusion is worst-signal-wins across RHR deviation and RIR delta.
- Green progression is 2.5% to 5%. Intermediate lifters top out at 4.0% by design (RIR surplus bonus is capped).
  Beginners start at 5.0%.
- Red: one flag = -15% load; two or more consecutive red flags = deload (-20% load, 70% volume).
- `consecutiveRedFlags` counts consecutive EVALUATIONS, not strictly consecutive calendar days. Intentional.
- Readiness `reasoning` text is regenerated from stored numbers on read, not persisted verbatim. Intentional.
- First-time exercises have no auto-computed weight; the user enters a starting weight manually.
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

## 6. Coding standards

- Idiomatic Kotlin: `val` over `var`, immutable data classes, sealed types for results/state, no `!!`.
- Coroutines + Flow. Suspend functions in repositories; `viewModelScope` in ViewModels.
- Compose: state hoisting, `collectAsStateWithLifecycle()`, small stateless composables, previews where cheap.
- Domain code must stay unit-testable on plain JVM with fake repositories. Add or update tests when
  changing domain logic. Never delete a failing test to make the build pass; fix the cause or ask.
- Keep comments short and explain WHY, especially at the guardrail/caching/pruning enforcement points.

## 7. How to work

- Make the smallest change that fixes the problem. Do not refactor unrelated files.
- After edits, run the build and unit tests and report the real results. Do not claim success without running them.
- If a requirement here conflicts with a request, say so and ask before proceeding.
