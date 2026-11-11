# Cardio report (docs/cardio-spec.md)

Not committed. `ClaudeAiClient.kt` model strings and `local.properties` were not touched or read.

## Scope note for the supervisor
The approved Project I scope says the app "focuses exclusively on resistance training". Cardio is a scope change decided by the owner on 11 Nov. The owner informs the supervisor. Cardio is local only: it never goes to the cloud AI, and the AI cannot plan it.

## Owner decisions taken during planning
1. `exercise_performances.rirAchieved` is now NULLABLE (as the spec says: "rir NULL"). `MIGRATION_8_9` rebuilds the table (ids, FKs and the three indices are kept).
2. Pool access is a separate profile column, `user_profile.hasPool`. Gym = every equipment value EXCEPT `POOL`, plus `POOL` when ticked. Home = ticked items, plus `POOL` when ticked.

## What changed
**Schema (v8 -> v9, `AppDatabase.kt`, `app/schemas/.../9.json`)**
- `master_exercises.trackingType TEXT NOT NULL DEFAULT 'STRENGTH'`; `user_profile.hasPool INTEGER NOT NULL DEFAULT 0`.
- `exercise_performances`: `rirAchieved` nullable, new nullable `durationSec`, `distanceMeters`, `effort`. A cardio log is ONE row: set 1, weight 0, reps 0, RIR NULL.
- `MigrationTest` extended (contiguity 1..8, full chain to 9, new `migrate8To9_...`).

**Library and equipment**
- New equipment tokens appended (old order stable): `TREADMILL, STATIONARY_BIKE, ROWER, ELLIPTICAL, STAIR_CLIMBER, JUMP_ROPE, POOL`, with exhaustive token mappers. `Equipment.CARDIO_OPTIONS`, `CARDIO_ALL`, `GYM_ALL`.
- 22 cardio exercises seeded (muscle group "Cardio", equipment type "Cardio"), existing names untouched. `TrackingType` / `TrackingTypeDb` with exhaustive mappers and an exhaustive Room converter. The seed sync (`updateByName`) now also writes `trackingType`.
- Profile: "Cardio equipment" chips (Home) and a "Swimming pool access" tick (Gym and Home). Profile hub text shows cardio items and the pool.
- Custom exercises: "Type: Strength / Cardio" in the create sheet (cardio hides muscle and compound chips, shows cardio equipment). Type is fixed after creation.

**Routines and logging**
- `RoutineExercise` gained `kind`, `minutes`, `effort` (trailing, with defaults). Saved routines now use their own storage DTO (`SavedRoutineJson`, `data/mapper`). Old JSON without `kind` loads as STRENGTH.
- Editor: "Cardio" filter in the picker, minutes stepper (5-60, step 5) and effort chips for a cardio item, a message when a second cardio item for a day is blocked. Validation [H]: 5-60 min, at most one cardio item a day, every day has strength work.
- Workout: new `CardioBlock` (Target line, prefilled minutes, optional km with one decimal, effort chips, ONE tick, no rest timer, no warm-ups, no Plates). Swap for cardio is a local list only. Resume restores a ticked cardio card.
- `WorkoutRepository.logCardio` and `getLastCardioResult`.

**Progression (`domain/overload/CardioOverload.kt`)**: `prescribeCardio` as specified, with callouts such as "Up 2 min: 22 min easy" and "Red: 14 min easy". New constants are in `AutoFitConstants.kt`.

**Exclusions and display**
- Excluded by cardio flag: volume, set counts, progress bar (a cardio item = 1 item), PRs, e1RM, best improver, `sessionRirDelta`/effort, the AI history (`toSummary`), the AI allowed list and equipment tokens, warm-ups, loadable weights (cardio never calls the strength path).
- Summary and History rows ("20 min, easy"), Exercise progress with a minutes metric, Today "Cardio this week: X of Y min" (hidden when the routine has no cardio) with the caption "Small and steady counts."

## Verify (real output)
- `.\gradlew.bat assembleDebug`: BUILD SUCCESSFUL.
- `.\gradlew.bat testDebugUnitTest`: **605 tests, 0 failures, 0 errors, 0 skipped** (was 524; 81 added, none removed or weakened).
- Instrumented: **32 tests, 0 failures** (was 31; `migrate8To9` added), including the full migration chain 1 -> 9 on the real schemas.
- `docs/reports/test-inventory.md` regenerated (counts and a new Cardio section).

## Existing tests changed (extended, not weakened)
- `MasterExerciseSeedDataTest`: "Cardio" added to the allowed muscle groups and equipment types; `coverage_fullGym` now uses `Equipment.GYM_ALL`.
- `EquipmentAvailabilityTest.gym_available...`: expects every value except `POOL` (the agreed decision).
- Test fakes got the two new `WorkoutRepository` methods and the new DAO parameter.

## Choices beyond the spec
- Domain keeps `LoggedSet.rir`, `SessionSet.rirAchieved`, `PreviousSet` and `LoggedSetRecord` non-null (`0` for a cardio row, never read, always behind the cardio flag) instead of making every strength type nullable. Only the DB column is nullable.
- Cardio "target" for the "minutes >= target" rule is the routine item's minutes (the prescribed minutes of the previous session are not stored).
- Yellow progresses like Green for cardio: the spec only lets Red and deload change it.
- The cap `min(45, 1.5 x routine)` never goes below the routine's own minutes (a 60-minute item is held, not cut). Red is applied after progression (22 -> 15). Minimum after Red/deload is 5.
- History text appends the distance when one was logged ("20 min, easy, 3.5 km").
- The AI response DTOs stay strict (no defaults), so malformed AI output is still `INVALID_RESPONSE`. Cardio defaults live only in the saved-routine JSON. Cardio equipment tokens are removed from the AI profile payload.
- A cardio exercise added in the Workout screen's "Add exercises" gets the 20 min / easy default.

## Could not verify / caveats
- `connectedDebugAndroidTest` through Gradle crashed ("Process crashed", 0 tests) on a freshly booted headless AVD, with no app stack trace. The same APKs run with `adb shell am instrument -w` passed 32/32. I did not run Gradle's connected task on the owner's emulator: it uninstalls the app (spec 7: do NOT uninstall). Tests ran on a separate, empty Medium_Phone AVD; I closed it. The owner's Pixel_8 emulator (emulator-5554) was not touched.
- The owner emulator checklist (spec section 7) was not performed; the UI (CardioBlock, editor, Today line, profile chips) is compiled and covered by ViewModel and pure tests, but not looked at on a screen. The existing UI smoke tests pass.
- Upgrade path on real data (v8 install with history -> v9) is covered by the migration test only; the owner should open the existing emulator install once and check history still shows.
- No Strong import changes (later spec); the cardio log model is ready (effort nullable, distance in metres).
