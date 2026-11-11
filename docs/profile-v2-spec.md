# Spec: profile-v2 (age, gender, experience levels, daily activity)

Save as `docs/profile-v2-spec.md`. Run with `/implement-spec docs/profile-v2-spec.md`.
Report to `docs/reports/profile-v2-report.md`. Run order: after strong-import (then routine-prompt; adherence-review and cardio only if the supervisor approves them).
Source of truth: `docs/training-principles.md` (v0.3) sections 0a and 0b; Project I portfolio FR-01 ("fitness level, age, gender, training goals, equipment access").

## 0. Ground rules (repeat of CLAUDE.md, all apply; CLAUDE.md was updated on 5 Nov)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- `domain/` pure Kotlin; numbers in `AutoFitConstants.kt`. No new dependencies.
- **Schema change to the NEXT version** (check the current one first; cardio and strong-import run before this). Explicit migration only; check the exported JSON; add it to `MigrationTest` and the full chain.
- Overload maths must give identical results for migrated users (see section 1).
- The routine prompt TEXT is changed in the next spec; here only add the new profile fields to the payload DTO (so the AI already receives them).
- Never weaken or delete existing tests.
- Plan first: how `ExperienceLevel` is stored and every `when` over it (overload base rates), the `user_profile` columns, the profile screen and the first-launch gate.

## 1. Experience levels
- Domain `ExperienceLevel { NEW, SOME, RETURNING, CONSISTENT }` with labels and descriptions exactly as principles 0a.
- `progressionTier()`: NEW/SOME/RETURNING -> BEGINNER rates, CONSISTENT -> INTERMEDIATE rates. **Every place that used BEGINNER/INTERMEDIATE for maths uses the tier**, so the overload numbers are identical for migrated users. Comment WHY.
- Migration: `BEGINNER` -> `SOME`, `INTERMEDIATE` -> `CONSISTENT` (UPDATE on the stored text).
- Profile screen: four large choice cards (label + description), one selected. When `NEW`/`SOME` and 5-6 days are chosen: a Caption "Most people new to training stick with 3-4 days a week." (not blocking).

## 2. Daily activity
- `DailyActivity { SEDENTARY, ON_FEET, PHYSICAL }`, labels/descriptions as principles 0b. Column `dailyActivity TEXT` NULLABLE (existing users have none).
- Profile screen: three choice cards. First launch requires it.
- Existing users (null): Today shows an `AppCard` "One new question: how active is your day?" with the three choices inline; answering saves it. Until then routine generation sends `null` and the prompt treats it as SEDENTARY (next spec).
- Sent to the AI as the enum value only (profile metadata).

## 3. Age and gender (FR-01)
- `user_profile.age INTEGER` (nullable for existing users) and `gender TEXT` (nullable): `Gender { MALE, FEMALE, PREFER_NOT_TO_SAY }`.
- Profile screen: "Age" number field (validation `AGE_MIN` 16 to `AGE_MAX` 90, constants; message "AutoFit is designed for ages 16 to 90.") and "Gender" chips with "Prefer not to say". First launch requires age; gender may be "Prefer not to say".
- Existing users: the same one-time Today card as daily activity asks for any missing field (age, daily activity) together.
- Privacy (NFR-04, handbook data rules): store only the age in years (no date of birth), no name. Both are sent to the AI as profile metadata (needed for routine design); nothing biometric is sent. Comment this at the payload builder.
- Payload: add `age` and `gender` to `ProfileMetadataDto` (null-safe).

## 4. Tests
- The new migration (instrumented): `BEGINNER` -> `SOME`, `INTERMEDIATE` -> `CONSISTENT`, `dailyActivity`, `age`, `gender` null.
- `progressionTier` mapping; overload regression: a migrated SOME / CONSISTENT user gets identical results to BEGINNER / INTERMEDIATE before.
- Age validation boundaries (15, 16, 90, 91, blank); gender mapper (all values both ways); daily-activity mapper.
- Payload: contains age, gender, dailyActivity, experience level; still no RHR, measurements, custom names (existing pruning tests pass).

## 5. Verification and report
Build, unit and instrumented tests (emulator), real counts, do not commit. Report: migration SQL + schema check, every `when` updated, files, test counts.

## 6. Owner emulator checklist (do NOT uninstall)
1. Update over the old build: profile shows the mapped level; Today asks for age and daily activity once.
2. Profile: four experience cards with descriptions; NEW + 6 days -> gentle suggestion; age 15 -> message.
3. Generate a routine: still works (the prompt text itself changes in the next spec).
