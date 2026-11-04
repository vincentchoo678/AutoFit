# Spec: exercise-library (bigger library, library browser, custom exercises)

Save as `docs/exercise-library-spec.md`. Run with `/implement-spec docs/exercise-library-spec.md`.
Report to `docs/reports/exercise-library-report.md`. Run order: 1 of 5 (then smart-workout, rest-notification, dark-mode, quality-tests).

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- `domain/` pure Kotlin; numbers in `AutoFitConstants.kt`; reuse theme, components, picker, swipe and sheet patterns. No new dependencies.
- **Schema change: version 7 -> 8** (custom flag). Explicit migration, never destructive; check `8.json`.
- **Never rename or remove an existing library exercise** (history and routines reference them; the sync matches by name). Only ADD.
- **AI boundary:** custom exercises are user-entered text. They are NEVER sent to the AI: excluded from the routine-generation allowed list and from AI swap candidates. They are usable everywhere locally (editor, picker, quick workouts, the swap sheet's "Pick from a list", history, progression). Comment this at both filter points. The hallucination guardrail is unchanged (an AI name must be in the allowed list, which never contains custom names).
- Never weaken or delete existing tests.
- Plan first: list the `master_exercises` columns and the existing values of `primaryMuscleGroup`, `equipmentType` and required equipment; the compound/isolation field (the rest-timer default uses one); how routines reference exercises (id or name); how the seed list is stored and synced; whether `exercise_performances` has a foreign key to `master_exercises` and its delete rule.

## 1. Expand the library (seed data only)
- Grow from 84 to **at least 160** exercises, using ONLY the existing muscle-group values and equipment values (if a group like "Forearms" or "Calves" is missing and you need it, STOP and list it in the plan for approval).
- Names: standard, unambiguous gym names in the existing style, equipment in the name when it disambiguates ("Dumbbell row", "Band pull-apart", "Inverted row (table)"). No duplicates case-insensitively, no near-duplicates of existing names (list any you considered and rejected).
- Fill the thin spots first: back and biceps for bodyweight-only and band-only users (e.g. inverted row, doorframe row, towel row, band row, band pull-apart, band curl, chin-up), then legs/glutes at home, then core, then more cable/machine variety for gym users.
- Each entry has correct muscle group, required equipment, equipment type and compound/isolation.
- **Coverage test (JVM, on the seed data):** for each equipment profile `bodyweight only`, `bands only` (+ bodyweight), `dumbbells only` (+ bodyweight), `full gym`: every major muscle group (chest, back, shoulders, biceps, triceps, legs/quads, hamstrings/glutes, core; map to the existing values) has at least `MIN_EXERCISES_PER_GROUP` available (3 for bodyweight-only, 4 for bands/dumbbells, 8 for gym). Plus: no duplicate names; every entry's muscle group and equipment are known values.
- Token note for the report: the routine prompt's allowed-name list grows; state the new number of names and that only the equipment-filtered list is sent (unchanged rule).

## 2. Custom exercises (schema v8)
- `master_exercises` gets `isCustom INTEGER NOT NULL DEFAULT 0`. Seed sync must never modify or delete rows with `isCustom = 1`.
- **Create** (sheet, from the library browser and from the picker when a search has no match: "Create \"<query>\""): name (2-40 chars, trimmed, must not equal any existing exercise case-insensitively), muscle group (`ChoiceChip`s of the existing values), required equipment (multi-select chips; none = bodyweight), compound or isolation (two chips; sets the default rest like library exercises). Save -> available immediately in the picker it came from.
- **Edit:** muscle group, equipment, compound/isolation always; name only if routines and history reference exercises by id (if routines store names, rename is not offered; say which in the report).
- **Delete:** only when the exercise is in no routine and has no logged sets; otherwise the menu shows "Used in <n> workouts / <routine>, can't be deleted" (never cascade-delete history).
- A future seed exercise with the same name as a custom one: the sync skips adding it and logs a warning (comment this edge case).

## 3. Library browser
- Entry points: Profile hub row "Exercise library", and the picker's existing search screen gains a "Create" action.
- Screen: `ScreenHeader` "Exercise library" + count; search field; chip rows: muscle groups (single select + "All"), and "Available to me" toggle (uses the profile's equipment, existing rule). List rows: name (17 sp SemiBold), "<muscle>, <equipment>" secondary, `InfoChip` "Custom" when custom. `PrimaryButton` "Create exercise".
- Detail: name, muscle group, equipment, compound/isolation, "Not available with your current equipment" caption when applicable, your history summary (sessions, best set; "Open progress" -> Exercise progress if any history), and for custom ones Edit / Delete.

## 4. Tests (JVM)
- Coverage tests (section 1).
- Custom name validation (empty, 1 char, 41 chars, equal to a library name in another case, trimmed).
- AI filters: allowed list for generation and swap candidates exclude custom exercises; the local "Pick from a list" includes them.
- Seed sync with a custom row present: custom row unchanged; colliding seed name skipped.
- Delete rule: blocked with history, blocked when in a routine, allowed otherwise.
- Mapper for the new column.

## 5. Verification and report
Build + unit tests, real results, do not commit. Report: new exercise count per muscle group and profile, rejected near-duplicates, migration SQL + schema check, rename decision, test counts.

## 6. Owner emulator checklist (do not uninstall: 7 -> 8 migration)
1. Update over the old build: routines, history, progress all intact.
2. Library browser: count >= 160; filter by Back + Available to me with a bodyweight-only profile -> several options.
3. Swap a back exercise as a no-equipment user -> candidates exist now.
4. Create "Ring row" (Back, no equipment, compound) from the picker -> add it to a routine and a quick workout, log it, see it in History and progress.
5. Swap away from an exercise whose group contains a custom exercise: the AI suggestion is never the custom one; "Pick from a list" shows it.
6. Try to delete the custom exercise after logging it -> blocked with the reason.
7. Generate a routine with AI -> still validates and saves (no custom names in it).
