# check-in report

## Result
- `.\gradlew.bat assembleDebug`: passed, no errors.
- `.\gradlew.bat testDebugUnitTest`: 1327 tests, 0 failures, 0 errors (counted from `app/build/test-results`).
- `.\gradlew.bat assembleDebugAndroidTest`: built. The instrumented `MigrationTest` was NOT run (owner runs it, see below).
- Room schema `app/schemas/.../14.json` was generated and contains `checkIn`.
- Nothing committed. Nothing installed on any emulator.

## Changes
Domain
- `domain/model/ReadinessModels.kt`: `enum CheckIn { FRESH, TIRED, RUN_DOWN }`; trailing `checkIn: CheckIn? = null` on `ReadinessInput` and `ReadinessAssessment`.
- `domain/readiness/EvaluateReadinessUseCase.kt`: check-in scored 0/1/2 and joined to `maxOf` (fallback path and full path). Null = old result.
- `domain/readiness/CheckInStore.kt` (new): port + `NoCheckInStore`.
- `domain/readiness/AssessReadinessUseCase.kt`: `checkInStore` param (default none), `isDemoActive()`, `Assessment.checkIn`, `hasData` includes the check-in, reason "You said: run down", `checkInWording()`. Demo ignores the check-in.
- `FinishWorkoutUseCase` / `SaveUnfinishedWorkoutUseCase`: unchanged. They already persist `Assessment.toReadinessInput()/toReadinessAssessment()`, which now carry the check-in (this is the "copy at finish").

Data
- `ReadinessHistoryEntity.checkIn: String?`; `ReadinessMappers.kt` (`CheckIn.toDb()`, `checkInFromDb()`, exhaustive `when`, unknown = null); `ReadinessRepositoryImpl` writes it on every upsert.
- `AppDatabase`: version 14, `MIGRATION_13_14` (`ALTER TABLE readiness_history ADD COLUMN checkIn TEXT`), registered in `MIGRATIONS`.
- `data/settings/SharedPreferencesCheckInStore.kt` (new, prefs file `autofit_check_in`, day + value). `AutoFitApplication` wires `checkInStore` into `assessReadiness`.

Presentation
- `common/ui/CheckInSheet.kt` (new): sheet with Fresh / A bit tired / Run down / Skip, plus `CheckInChips`.
- `WorkoutViewModel`: `showCheckInSheet`, `onCheckIn()`. `init` shows the sheet and waits for the tap BEFORE the single `assessReadiness()` call, only when not resuming, not Demo and not already asked today. `WorkoutScreen` shows the sheet. `AutoFitNavHost` passes the store.
- `ReadinessViewModel` / `ReadinessScreen`: "How you feel today" card with "You said: ..." and chips (`canEditCheckIn`: store present, not Demo, no finished row for today). `onCheckIn` re-assesses.
- `ReadinessPresentation.readinessHistoryRows`: reason starts with "You said: ..." when the row has a check-in.

## Tests added
- `EvaluateReadinessUseCaseTest`: fusion table (none / RHR Green / RHR Red / effort Yellow), skipped = old result for 7 cases.
- `CheckInAssessTest` (new): no answer, Fresh only (Green, hasData), Run down (Red, reason, persisted fields), Run down twice = deload, Demo ignores it.
- `WorkoutViewModelTest`: sheet once per day and uses the answer; skip behaves as before; not on resume; not in Demo.
- `RoutinePayloadProfileTest.payload_json_neverContainsTheCheckIn` (privacy).
- androidTest `MigrationTest.migrate13To14_...` (built, not run).
- `FakeCheckInStore` added to `testing/Fakes.kt`.

## Existing assertions changed (listed per spec rule)
Both are DB-version assertions in androidTest `MigrationTest`: `everyMigrationIsRegisteredAndContiguous` (`1..12` to `1..13`) and `fullChain_...` (target version 13 to 14). No unit-test assertion was changed.

## Choices beyond the spec
- Separate small store (`autofit_check_in` prefs file) instead of new `SettingsRepository` methods, so existing fakes keep compiling.
- Swiping the sheet away counts as Skip, so the workout always opens.
- Skip also marks the day as asked (never asked twice).
- A broken prefs read is treated as no check-in.
- The Readiness card is hidden when there is nothing to show and editing is closed.

## Not verified
- No on-device run: sheet appearance, the Readiness card layout, and the owner checklist (spec section 4) are unverified.
- `MigrationTest` (instrumented) not run. The history-row wording with a check-in has no dedicated unit test.
- Today screen card does not mention the check-in beyond the shared `hasData`/level (not requested).

## Owner commands (emulator-5556 only, never 5554)
```
.\gradlew.bat assembleDebug assembleDebugAndroidTest
adb -s emulator-5556 install -r app\build\outputs\apk\debug\app-debug.apk
adb -s emulator-5556 install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
adb -s emulator-5556 shell am instrument -w com.autofit.test/androidx.test.runner.AndroidJUnitRunner
```
Then follow spec section 4 (backup before touching emulator-5554).
