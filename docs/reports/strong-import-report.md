# Strong import report (docs/strong-import-spec.md)

Not committed. `ClaudeAiClient.kt` model strings and `local.properties` were not touched or read. No new dependencies. Everything is local: no AI call, no AI payload change.

## What I did not have
The owner's real `strong_workouts.csv` (462 workouts, 86 exercise names) is not in the repo and I did not look for it elsewhere. So:
- The alias table is written from the standard Strong exercise names, not from the owner's 86 names.
- I cannot report how many of the owner's names auto-match. The import preview shows it ("Exercises: N matched, M need a decision"), and the review screen handles the rest.
- All tests use small synthetic fixtures in `app/src/test/resources/strong/` (invented values, 3 files).

## Migration (schema 9 -> 10)
```sql
ALTER TABLE `workout_logs` ADD COLUMN `importSource` TEXT
ALTER TABLE `workout_logs` ADD COLUMN `importBatchId` TEXT
CREATE INDEX IF NOT EXISTS `index_workout_logs_importBatchId` ON `workout_logs` (`importBatchId`)
```
Both columns are nullable with no default, so every existing workout stays "recorded in AutoFit". `MIGRATIONS` has `MIGRATION_9_10`; `app/schemas/.../10.json` was generated. `MigrationTest` has `migrate9To10_...`, the contiguity test now checks 1..9, and the full chain runs to 10.

## What changed
**Pure domain (`domain/importing/`, JVM-tested)**
- `StrongCsvParser`: hand-written RFC 4180 parser (BOM, quotes, `""`, newlines in quotes, CRLF), header lookup by name, durations (`1h 58m`, `1h`, `41m`, `48s`), set kinds (number, W, D, F, other). Bad rows are counted, never thrown.
- `StrongImportPlan`: `buildImportPlan` (group by Date, convert units, skip W and D, RPE to RIR, cardio-shaped rows) and `resolveImport` (renumber per exercise per workout, drop duplicates by start second, all-or-nothing per workout).
- `StrongNames` and `StrongAliases`: exact, then `<Movement> (<Equipment>)` to `<Equipment> <Movement>`, then the alias table; "Assisted" only ever matches exactly; inference of muscle group, equipment and cardio for new custom exercises.
- `ImportRepository` port.

**Data**
- `WorkoutLogEntity.importSource` / `importBatchId` (+ index), `ImportDao` (one transaction per batch, remove a batch), `ImportRepositoryImpl`. The ids of custom exercises an import created are kept in SharedPreferences (no table), so removal can clean up the unused ones.
- Imported workouts are completed workouts with `routineId = null`, set rows timestamped from the workout's own historical time, one second apart. No readiness rows are created.

**Presentation**
- Profile hub row "Import workout history" -> `ImportScreen`: Choose file (`OpenDocument`, `text/csv`, `text/comma-separated-values`, `*/*`), options (kg/lb, workout names, include drop sets), preview, review of unmatched names (Match to... / Create as custom with editable group, equipment and type / Skip), Apply, progress, result card, and "Remove imported data" with the confirm dialog.
- History cards show "Imported" next to the date.
- Demo tools card: title "Demo tools (debug build)", the help line from the spec under the buttons, still debug-only.

## The skipped counts for the synthetic fixture (`strong_sample.csv`)
18 data lines: 16 parsed, 2 invalid (unreadable weight, unreadable date).

| | |
|---|---|
| Workouts | 5 |
| Importable sets | 11 |
| Warm-ups skipped | 1 |
| Drop sets skipped | 1 (included with the option) |
| Cardio / timed rows | 3 (running, walking, a timed plank) |
| Invalid rows | 2 |
| Duplicates | 0 (5 on a second import) |
| Exercises | 8 matched, 2 need a decision (a farmer's walk with emoji, and an Assisted pull-up) |

After applying (farmer's walk created as custom, the Assisted one created as custom by default): 5 workouts, 11 sets, 2 cardio logs, 1 timed row skipped.

## Auto-matched Strong names (tested against the real seed library)
Rule 1 or 2 (no alias needed): Bench Press (Barbell / Dumbbell), Overhead Press (Barbell), Squat (Barbell), Front Squat (Barbell), Deadlift (Barbell), Romanian Deadlift (Barbell / Dumbbell), Leg Press (Machine), Leg Extension (Machine), Hip Thrust (Barbell), Lateral Raise (Cable), Shrug (Dumbbell), Pull Up, Chin Up, Push Up, Hanging Leg Raise, Walking, Goblet Squat (Kettlebell), Curl (Barbell), Plank (Bodyweight).
Via the alias table: Incline Bench Press (Dumbbell / Barbell), Overhead Press (Dumbbell), Bent Over Row (Barbell), Lat Pulldown (Cable), Seated Row (Cable), Seated Leg Curl (Machine), Lateral Raise (Dumbbell), Face Pull (Cable), Bicep Curl (Dumbbell / Barbell), Hammer Curl (Dumbbell), Triceps Pushdown (Cable), Chest Fly (Dumbbell), Standing Calf Raise (Machine), Running (Treadmill).

## The alias table (`StrongAliases.kt`, 47 rows; a unit test checks every target exists)
Arms: Bicep Curl (Dumbbell) -> Dumbbell Curl; (Barbell) -> Barbell Curl; (Cable) -> Cable Curl; Hammer Curl (Dumbbell) -> Hammer Curl; Preacher Curl (Barbell) -> Preacher Curl; (Machine) -> Machine Preacher Curl; Triceps Pushdown (Cable) -> Triceps Pushdown; Skull Crusher (Barbell) -> Lying Barbell Triceps Extension.
Shoulders: Lateral Raise (Dumbbell) -> Lateral Raise; Overhead Press (Dumbbell) -> Dumbbell Shoulder Press; Arnold Press (Dumbbell) -> Arnold Press; Rear Delt Fly (Dumbbell) -> Rear Delt Fly; Reverse Fly (Machine) and Rear Delt Reverse Fly (Machine) -> Reverse Pec Deck; Face Pull (Cable) -> Face Pull.
Chest: Chest Fly (Dumbbell) -> Dumbbell Fly; (Cable) -> Cable Fly; (Machine) -> Pec Deck; Incline Bench Press (Dumbbell) -> Incline Dumbbell Press; (Barbell) -> Incline Barbell Bench Press; Decline Bench Press (Dumbbell) -> Decline Dumbbell Press; Incline Chest Press (Machine) -> Incline Machine Press; Chest Press (Machine) -> Machine Chest Press; Bench Press - Close Grip (Barbell) -> Close-Grip Bench Press; Bench Press (Smith Machine) -> Smith Machine Bench Press.
Back: Bent Over Row (Barbell) -> Barbell Row; (Dumbbell) -> Dumbbell Row; Seated Row (Cable) -> Seated Cable Row; (Machine) -> Machine Row; Iso-Lateral Row (Machine) -> Machine Row; Lat Pulldown (Cable) -> Lat Pulldown; Straight Arm Pulldown (Cable) -> Straight-Arm Pulldown.
Legs: Goblet Squat (Dumbbell) -> Goblet Squat; Seated Leg Curl (Machine) and Lying Leg Curl (Machine) -> Leg Curl; Hip Abduction / Adduction (Machine) -> Hip Abduction / Adduction Machine; Squat (Smith Machine) -> Smith Machine Squat.
Cardio: Running (Treadmill) -> Treadmill Run; Walking -> Walking; Running and Running (Outdoor) -> Outdoor Run; Cycling -> Cycling (Outdoor); Cycling (Indoor) -> Stationary Bike; Rowing (Machine) -> Rowing Machine; Elliptical Trainer -> Elliptical; Stair Machine and Stairmaster -> Stair Climber (Machine).

## Verify (real output)
- `.\gradlew.bat assembleDebug`: BUILD SUCCESSFUL.
- `.\gradlew.bat testDebugUnitTest`: **743 tests, 0 failures, 0 errors, 0 skipped** (was 666; 77 added: parser 13, plan 18, names 15, ViewModel 17, format 8, imported-row mappers 6).
- Instrumented (`adb shell am instrument -w` on a clean Medium_Phone AVD): **49 tests, 0 failures** (was 36; `migrate9To10` 1, `ImportRulesTest` 10, 2 new smoke tests).
- `docs/reports/test-inventory.md` regenerated (counts and a new "Strong import" section).
- No existing test was weakened. `LoggedSet.rir` and `PreviousSet.rirAchieved` became nullable (see below); existing tests compile and pass unchanged.

## Bugs the new tests caught (fixed)
- Alias keys containing a hyphen (`bench press - close grip`, `iso-lateral row`) could never match, because the lookup key turns hyphens into spaces.
- A crunch was inferred as cardio ("crunch" contains "run"). Cardio words now match at word starts only, and "walk" was removed from them (a farmer's walk is strength; walking cardio is caught by the alias table and by time-only rows).

## Choices beyond the spec
- **Unknown RIR is not RIR 0.** An imported set without RPE has `rirAchieved = null`. Showing or using it as 0 would read as a very hard session. So: `LoggedSet.rir` and `PreviousSet.rirAchieved` are nullable; the History detail shows no RIR for such a set; the weighted overload input (`PerformanceLog.lastRirAchieved`) uses the target RIR when the stored RIR is null ("on target"), and bodyweight progression ignores missing RIRs. Result: prescriptions continue from the real imported weights instead of being held back.
- **Timed rows of a strength exercise** (a timed plank has Seconds only) are skipped and counted ("timed rows"). The spec's cardio rule would otherwise turn them into a cardio log of a strength exercise. They become cardio logs only when the matched exercise is cardio. Unmatched names whose rows are all time or distance default to a custom CARDIO exercise.
- **Several cardio rows** of one exercise in one workout are summed into ONE log (AutoFit stores one cardio row per exercise per workout).
- **Imported workouts and the AI:** the routine-generation path is unchanged (`getRecentCompletedWorkouts(limit = 2)`). Imported sets have no RIR, so the existing mapper that compresses them for the AI leaves them out; imported data therefore never adds anything to a payload beyond that rule, and custom names are still filtered.
- **"Last done" on the Routine tab** ignores imported workouts (`observeLastDoneByDay` now has `importSource IS NULL`), so an imported day named like a routine day does not look like that routine's session.
- **Readiness "last session":** not changed. If the newest completed workout is an imported one, it has no RIR evidence, so the readiness RIR signal is empty until the next AutoFit workout (matches "unknown effort is not evidence").
- Names longer than 40 characters are shortened for the custom exercise. If creating one fails, the import stops before inserting anything and removes the custom exercises it made.
- With nothing new to import (everything is a duplicate) no custom exercise is created.

## Not verified / caveats
- The owner emulator checklist (spec section 9) was not run: no real Strong file, and I did not look at the new screens on a device. The preview and review screens are covered by two Compose smoke tests; the file picker (`OpenDocument`) itself is not tested.
- `connectedDebugAndroidTest` through Gradle was not used (it uninstalls the app; the owner's Pixel_8 install was not touched). The suite ran with `am instrument` on a separate empty AVD, which I closed.
- Performance on the real 6,200-row file is not measured. Parsing and matching run on a background dispatcher and inserts are 50 workouts per transaction; the synthetic test with 120 workouts checks the batching only.
- The demo tools card stays in **debug builds only** (it is the demo of the real Health Connect integration). It is never shown in a release build, and the release build is not used for the demo.
