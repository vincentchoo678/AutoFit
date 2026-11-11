# Spec: strong-import (import workout history from a Strong CSV export) + demo tools

Save as `docs/strong-import-spec.md`. Run with `/implement-spec docs/strong-import-spec.md`.
Report to `docs/reports/strong-import-report.md`. Run order: after cardio, before profile-v2 (each uses the NEXT schema version).

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- `domain/` pure Kotlin (the CSV parser and the mapping logic live there, tested on the JVM); numbers in `AutoFitConstants.kt`. No new dependencies (file picking with the Storage Access Framework `ActivityResultContracts.OpenDocument`, no storage permission; CSV parsing hand-written, RFC 4180 quoting).
- **Schema change to the NEXT version** (check the current one first). Explicit migration; add it to `MigrationTest` and the full chain.
- **Local only:** imported data is never sent to the AI. The existing pruning rule still applies: routine generation sends only the last two COMPLETED workouts, compressed, and custom exercise names are filtered out (imported names that become custom exercises are therefore never sent).
- Imported workouts are completed workouts: they feed History, PRs, progress charts, Today stats and the overload engine's "last performance" (so prescriptions continue from the user's real weights). They create NO readiness rows.
- Never weaken or delete existing tests.
- Plan first: how a completed workout and its sets are inserted today (repository/DAO), the bodyweight rule, the custom-exercise creation path, and the exact list of Strong names that auto-match (section 3) against the current library.

## 1. The file format (Strong app "Export data" CSV; verified on the owner's file)
- Header: `Date,Workout Name,Duration,Exercise Name,Set Order,Weight,Reps,Distance,Seconds,RPE` (UTF-8, may start with a BOM; fields may be quoted; names can contain commas, apostrophes, emoji, trailing spaces).
- One row per set. A workout = all rows with the same `Date` (format `yyyy-MM-dd HH:mm:ss`, local time, the START time). `Duration` is the same on every row of a workout: `1h 58m`, `1h`, `41m`, `48s`, `1h 2m` (parse h / m / s parts).
- `Set Order`: `1..n` normal sets, `W` warm-up, `D` drop set (others possible, e.g. `F` failure).
- `Weight` in the user's unit (no unit column), `0` for bodyweight. `Reps` decimal text (`8.0`). `Distance` and `Seconds` used for cardio rows (e.g. `Running (Treadmill)`, `Walking`). `RPE` usually empty, sometimes `8`, `9`, `10`.
- The owner's file: 6,200 rows, 462 workouts (2024-04-22 to 2026-11-10), 86 exercise names, 22 workout names.

## 2. Mapping rules (pure functions, tested)
- **Workout:** `startedAtMillis` = Date (device time zone), `completedAtMillis` = start + Duration (if Duration < 1 min or missing: start + 1 min), `routineDayName` = Workout Name or "Imported workout" (user option, section 4), `routineId` = null, new column `importSource = 'STRONG_CSV'` and `importBatchId` (one id per import run).
- **Sets:** normal numbered sets imported in order, renumbered 1..n per exercise per workout. `W` rows skipped (AutoFit never stores warm-ups). `D` drop sets: skipped by default (they would distort "last performance"; option to include). `F` and any other non-numeric order: imported as a normal set (`F` -> RIR 0).
- **RIR:** from RPE when present: `RIR = clamp(10 - RPE, 0, 5)`; empty RPE -> RIR null. `targetRir` null (Strong has no target), so imported sessions never produce a readiness RIR signal (correct: unknown effort is not evidence).
- **Weight unit:** the user picks kg or lb on the import screen (default kg); lb converts with 0.45359237 and rounds to 2 decimals. Reps rounded to Int.
- **Cardio rows** (Seconds > 0 or Distance > 0 with Weight 0 and Reps 0): imported as cardio logs (cardio spec section 4b): durationSec = Seconds, distance (file unit km, or miles when lb is chosen -> convert) to meters, effort null. `Running (Treadmill)` -> Treadmill Run, `Walking` -> Walking (add both to the alias table).
- **Duplicates / re-import:** a workout whose `startedAtMillis` (to the second) already exists is skipped, so importing the same file twice adds nothing.
- Rows with unparsable values: skipped and counted (never crash, never partially insert a workout: a workout is inserted with all its valid sets or not at all).

## 3. Exercise name matching
Order (case-insensitive, trimmed, repeated spaces collapsed):
1. Exact match with a library or custom exercise name.
2. Strong naming `<Movement> (<Equipment>)` -> AutoFit naming `<Equipment> <Movement>` (e.g. `Bench Press (Dumbbell)` -> `Dumbbell Bench Press`, `Lateral Raise (Cable)` -> `Cable Lateral Raise`, `Squat (Barbell)` -> `Barbell Squat`, `Leg Extension (Machine)` -> `Leg Extension`, `Pull Up` -> `Pull-Up`).
3. A small explicit alias table in `domain/importing/StrongAliases.kt` for the owner's common names that rules 1-2 miss (list every alias in the report; only map when it is truly the same exercise).
4. Anything still unmatched goes to the review step (section 4). Never fuzzy-guess silently.
Special cases: names containing "Assisted" are never merged into the unassisted exercise (assistance weight is not added load); they default to "Create as custom". Equipment and muscle group for a new custom exercise are inferred from the bracket (`Dumbbell`, `Barbell`, `Cable`, `Machine`, `Smith Machine` -> machines token, `Bodyweight`/none -> bodyweight) and a keyword table (press/fly/dip -> Chest; row/pull/pulldown -> Back; raise/press overhead -> Shoulders; curl/extension(triceps)/pushdown -> Arms; squat/lunge/leg/calf/deadlift -> Legs; crunch/raise(leg/knee)/twist/plank -> Core), editable on the review screen.

## 4. UI
- Profile hub -> new row "Import workout history" -> screen:
  1. "Choose file" (OpenDocument, MIME `text/csv`, `text/comma-separated-values`, `*/*` fallback). Caption: "Supports CSV exports from the Strong app."
  2. Options: weight unit (kg / lb), workout names ("Use names from the file" / "Name them 'Imported workout'"), include drop sets (off).
  3. **Preview** (parsed in the background, nothing saved yet): "462 workouts, 24 Apr 2024 - 10 Nov 2026, 6,151 sets", skipped counts (warm-ups, drop sets, cardio, duplicates, invalid rows), and "Exercises: 61 matched, 25 need a decision".
  4. **Review exercises** (only the unmatched ones): each Strong name with its set count and three choices: "Match to..." (library/custom picker, pre-filtered by inferred muscle group), "Create as custom exercise" (with the inferred group/equipment, editable), "Skip". "Apply" is enabled when every name has a decision.
  5. **Import**: one database transaction per batch of workouts (e.g. 50), progress bar, then a result card ("Imported 462 workouts"). Custom exercises are created first (they are local-only, never sent to the AI).
- History shows imported workouts like any other (optional small "Imported" caption on the card).
- "Remove imported data" (on the import screen, if any import exists): deletes all workouts of a chosen import batch (sets cascade) after a confirm dialog ("Delete 462 imported workouts? Your AutoFit workouts are kept."); custom exercises created by the import are deleted only if no longer used.

## 5. Demo tools (keep and tidy; for the supervisor demo)
- The Health Connect test-data card stays in **debug builds** (it is the demo of the real Health Connect integration). Rename its title to "Demo tools (debug build)" and keep: Green +1.7 %, Yellow +5 %, Red +8.3 %, Clear. If the weekly check-in exists, its debug buttons live in the same card.
- Add one line of help text under the buttons: "Seeds 7 days of resting heart rate at 60 bpm plus today's value. Readiness updates automatically. A deload needs two finished workouts on Red days."
- Never shown in release builds; the release build is not used for the demo (state this in the report).

## 6. Storage (next schema version)
`workout_logs`: add `importSource TEXT` (nullable; `STRONG_CSV`) and `importBatchId TEXT` (nullable). Index on `importBatchId`. Existing rows null. (No other table changes; custom exercises use the existing `isCustom`.)

## 7. Tests (JVM unless noted)
Use small synthetic CSV fixtures in `app/src/test/resources/` (do NOT commit the owner's real export).
- Parser: BOM; quoted names with commas and apostrophes; emoji names; trailing spaces; durations `1h 58m`, `1h`, `41m`, `48s`; decimal reps; empty RPE.
- Grouping by Date; renumbering; `W` skipped; `D` skipped by default and included with the option; `F` -> RIR 0; RPE 8 -> RIR 2; RPE 10 -> RIR 0.
- lb conversion; cardio rows skipped (or imported if cardio exists); invalid row skipped and counted; a workout is all-or-nothing.
- Name matching: exact, bracket rule, alias, "Assisted" never merged, unmatched -> review.
- Duplicate import adds nothing; remove-batch deletes only that batch.
- Imported workouts: appear in history order, produce PRs, feed `getLastPerformanceForExercise`, create no readiness rows, never appear in an AI payload beyond the last-two-completed rule (pruning test with imported data: custom names filtered).
- Migration (instrumented) and the full chain.

## 8. Verification and report
Build, unit and instrumented tests, real counts, do not commit. Report: migration SQL, the auto-matched list and the alias table, the skipped counts for a synthetic fixture, files, test counts.

## 9. Owner emulator checklist (do NOT uninstall)
1. Copy `strong_workouts.csv` to the emulator (drag it onto the emulator window: it lands in Downloads).
2. Profile -> Import workout history -> choose the file -> preview shows 462 workouts and the skipped counts.
3. Review the unmatched exercises (match or create custom), Import -> History shows workouts back to April 2024; calendar and progress charts filled; Today's weekly chart and personal bests populated.
4. Start a workout with an exercise you did in Strong (e.g. Incline Bench Press (Dumbbell) -> its AutoFit match): the prescription continues from your last Strong weight.
5. Import the same file again -> "0 new workouts (462 duplicates)".
6. Remove imported data -> history back to the AutoFit-only workouts; import again for the demo.
7. Demo tools card: Green / Yellow / Red still work on top of the imported history.
