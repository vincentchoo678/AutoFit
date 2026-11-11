# profile-v2 report

Spec: `docs/profile-v2-spec.md`. Not committed. No AI call changed except the payload DTO gaining three fields; the routine prompt TEXT, model strings and `local.properties` are untouched. No new dependencies.

## Changes

### 1. Experience levels (domain)
- `ExperienceLevel { NEW, SOME, RETURNING, CONSISTENT }` with `label` and `description` copied from `docs/training-principles.md` 0a (`domain/model/OverloadModels.kt`).
- `progressionTier()`: NEW/SOME/RETURNING give `ProgressionTier.BEGINNER`, CONSISTENT gives `INTERMEDIATE`, with a WHY comment (migrated users keep identical maths).
- `CalculateProgressiveOverloadUseCase.handleGreen` now picks the base percent from the tier. The rationale sentence also names the tier ("beginner baseline" / "intermediate baseline"), so the wording a user sees is exactly what it was before (the first version of my change printed "some baseline"; a test caught it).
- New `domain/model/ProfileFields.kt`: `DailyActivity` (3 values, labels from 0b), `Gender` (MALE, FEMALE, PREFER_NOT_TO_SAY), `validateAge` / `AgeCheck`, `UserProfile.needsMoreInfo()`, `ExperienceLevel.suggestsFewerDays()`, the hint text.
- `UserProfile` gains nullable `age`, `gender`, `dailyActivity`. `AutoFitConstants`: `AGE_MIN = 16`, `AGE_MAX = 90`.

### 2. Data and migration 10 to 11
- `UserProfileEntity`: nullable `dailyActivity TEXT`, `age INTEGER`, `gender TEXT` (no SQL default, to match the migration).
- `AppDatabase` version 11, `MIGRATION_10_11` registered in `MIGRATIONS`:
  ```sql
  UPDATE `user_profile` SET `experienceLevel` = 'SOME' WHERE `experienceLevel` = 'BEGINNER'
  UPDATE `user_profile` SET `experienceLevel` = 'CONSISTENT' WHERE `experienceLevel` = 'INTERMEDIATE'
  ALTER TABLE `user_profile` ADD COLUMN `dailyActivity` TEXT
  ALTER TABLE `user_profile` ADD COLUMN `age` INTEGER
  ALTER TABLE `user_profile` ADD COLUMN `gender` TEXT
  ```
- Schema check: `app/schemas/.../11.json` was exported by the build and diffed against `10.json`. The only differences are the `user_profile` `createSql`, the three new field entries and the identity hash.
- `ProfileMappers.kt`: exhaustive `when` in both directions for experience, gender and daily activity (no `valueOf`). The read side also accepts the legacy `BEGINNER` / `INTERMEDIATE` text and falls back to SOME / PREFER_NOT_TO_SAY / SEDENTARY for unknown text.

### 3. Payload
- `ProfileMetadataDto` gains `age: Int?`, `gender: String?`, `dailyActivity: String?` (default null; the default `Json` does not encode defaults, so an unanswered field is omitted rather than sent as null). `RoutinePayloadBuilder.toDto()` fills them, with a privacy comment (age in years only, no date of birth, no name, nothing biometric). The `experienceLevel` field now carries the new enum name.

### 4. Profile screen
- New `ChoiceCard` (label, description, 2 dp border when selected) and `AgeField` in `presentation/common/ui/ChoiceCard.kt`, reused by the Today card.
- `ProfileSetupScreen`: four experience cards, an "About you" section (Age field with the message "AutoFit is designed for ages 16 to 90.", Gender chips including "Prefer not to say"), three daily-activity cards, and the non-blocking caption "Most people new to training stick with 3-4 days a week." for NEW/SOME with 5 or 6 days.
- `ProfileViewModel`: `ageText`, `ageError`, `gender`, `dailyActivity`, `activityError`; validates as the user types (quiet while empty); `save()` is blocked until the age is valid and a daily activity is chosen; an unchosen gender is stored as PREFER_NOT_TO_SAY.

### 5. Today card for existing users
- `TodayUiState.missingAge` / `missingActivity` (profile exists but the answer is null) and `profileNeedsInfo`. `TodayViewModel.saveMissingProfile(age, activity)` fills only what was missing and never overwrites an existing answer.
- New `ProfileQuestionCard` ("One new question: how active is your day?") above the readiness section, asking for only the missing fields; Save stays disabled until each shown question has a valid answer. Until answered, routine generation sends null.

## Every `when` / usage over `ExperienceLevel` that was updated
| Place | Change |
|---|---|
| `CalculateProgressiveOverloadUseCase.handleGreen` (maths) | `progressionTier() == BEGINNER` instead of `== BEGINNER` |
| same file, rationale string | tier name instead of level name |
| `ProfileMappers.toEntity` / `toDomain` | exhaustive `when` over four values; legacy text read |
| `RoutineHomePresentation.profileSubtitle` | `label.lowercase()` instead of a two-branch `when` |
| `ProfileSetupScreen` | label `when` removed, cards use `label` + `description` |
| `ProfileHubScreen.label()` and `GenerateScreen.chipLabel()` | return `label` (two-branch `when` removed) |
| `AutoFitNavHost` (two fallbacks) | `BEGINNER` to `SOME` |
| `ProfileViewModel` default | `BEGINNER` to `SOME` |
| previews in `ProfileHubScreen`, `ProfileSetupScreen`, `GenerateScreen`, `RoutineSelectionScreen` | `INTERMEDIATE` to `CONSISTENT` |
| `RoutinePayloadBuilder` | still `experienceLevel.name` (now one of the four names) |

## Tests
Existing tests: `ExperienceLevel.BEGINNER` to `SOME` and `INTERMEDIATE` to `CONSISTENT` (mechanical; no assertion weakened or deleted) in 14 unit-test files (`RoutinePayloadCardioTest`, `RoutinePayloadCustomExerciseTest`, `CardioMappersTest`, `ImportedWorkoutMappersTest`, `ProfileMappersTest`, `EquipmentAvailabilityTest`, `BodyweightOverloadTest`, `CalculateProgressiveOverloadUseCaseTest`, `LoadableWeightTest`, `RoutineHomePresentationTest`, `ViewModelsTest`, `CardioWorkoutViewModelTest`, `WorkoutFlexViewModelTest`, `WorkoutViewModelTest`) and `androidTest/.../ImportRulesTest`.
- One expectation changed because the text itself changed: `RoutineHomePresentationTest` now expects "Hypertrophy, consistent, full gym access" and "..., some experience, home equipment" (was "intermediate" / "beginner").
- The raw SQL strings 'BEGINNER' / 'INTERMEDIATE' in old-schema inserts (`MigrationTest` 2 to 3, 8 to 9, and the two legacy-text entity rows in `CardioMappersTest` / `ProfileMappersTest`) were left on purpose: they describe old data.

New unit tests (+35 in total):
- `ProfileV2Test`: tier mapping; exact labels and descriptions; overload regression (SOME gives +5% and 100 kg becomes 105 kg, CONSISTENT +2.5%, NEW / SOME / RETURNING identical across all readiness levels and RIR surplus); rationale wording unchanged; age 15, 16, 90, 91, blank, spaces, text, negative; the age constants; the fewer-days hint rule; `needsMoreInfo`.
- `ProfileV2MappersTest`: all values both ways for experience, gender, daily activity; legacy and unknown text; full profile round trip; migrated entity reads null age, gender, activity.
- `RoutinePayloadProfileTest`: age, gender, dailyActivity, experience level in the payload; nulls omitted from the JSON; no RHR, heart-rate, measurement or birth-date text in the JSON. The existing pruning tests still pass.
- `ProfileViewModelTest`: save blocked without age or without activity; age 15 message; quiet empty field and digits only; valid save with default gender; explicit gender; edit pre-fill; an existing user without answers cannot save an edit before answering.
- `TodayProfileQuestionTest`: card shown for an unanswered profile, only the missing field asked, no card for a complete or missing profile, saving fills only what is missing and never overwrites.

New instrumented tests (+11): `MigrationTest` 10 to 11 (BEGINNER to SOME with the other columns untouched, INTERMEDIATE to CONSISTENT, no profile row, new columns writable), the contiguity list now `1..10` and the full chain ends at 11; `SmokeTest` (+7): four experience cards with descriptions, the daily-activity cards and gender chips, the days suggestion for NEW with 6 days, no suggestion at 4 days, the age message, the Today card (Save disabled until age and activity are answered; only the missing question asked).

## Verification (real output)
- `.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest`: BUILD SUCCESSFUL. Unit tests summed from `build/test-results` (cleared first): **832 tests, 0 failures, 0 skipped** (797 before).
- Debug and test APKs installed with `adb install -r` (no uninstall), then `adb shell am instrument -w com.autofit.test/androidx.test.runner.AndroidJUnitRunner` on the emulator: **OK (66 tests)** (55 before): `MigrationTest` 16, `SmokeTest` 23, `DaoRulesTest` 16, `ImportRulesTest` 10, `ExampleInstrumentedTest` 1.

## Choices beyond the spec
- A profile that already exists but has no age or daily activity cannot be re-saved from the Profile screen until both are answered (same rule as first launch). Gender stays optional.
- `profileSubtitle` (routine home) shows the level label in lower case ("some experience").
- The age field keeps only digits (max 3) so the error message is about the range, not about stray characters.
- Changing age or daily activity in the Profile screen counts as a profile change, so the existing "regenerate your routine?" prompt can appear after it.
- Not done on purpose: everything NEW / SOME specific in `CLAUDE.md` (no RIR, rep-completion progression, effort tap). None of it exists in the code yet and it belongs to the separate beginner-effort spec; here NEW / SOME / RETURNING only share the beginner rates.

## Not verified
- Looks and spacing of the new cards, the Today card placement, and dark mode were not checked by eye. Smoke tests only assert that things render and respond.
- The owner checklist (update over the old build, real-device migration of the owner's existing database, generating a routine) was not run. The migration is covered by `MigrationTest` on test databases; the owner's app on the emulator was updated in place with `adb install -r` but not launched, so its own database migrates on its first start.
- A real routine generation against the Claude API was not run; the payload shape is covered by unit tests only.
