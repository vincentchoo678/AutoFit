# Spec: cardio (cardio exercises and cardio blocks)

Save as `docs/cardio-spec.md`. Owner decision (11 Nov): add cardio. The approved Project I scope says the app "focuses exclusively on resistance training", so the owner informs the supervisor and records the scope change in the report.
Run with `/implement-spec docs/cardio-spec.md`. Report to `docs/reports/cardio-report.md`. Run order: FIRST (before strong-import, so cardio rows in the Strong export can be imported).
Source of truth: `docs/training-principles.md` section 6b.

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- `domain/` pure Kotlin; numbers in `AutoFitConstants.kt`. No new dependencies.
- **Schema change to the NEXT version** (check the current one first). Explicit migration; add it to `MigrationTest`.
- **Strength maths unchanged:** overload, bodyweight progression, loadable weights, warm-ups, PRs, e1RM, volume and the readiness RIR signal ignore cardio entirely; their tests pass unchanged.
- Never weaken or delete existing tests.
- Plan first: how routine JSON serialises an exercise (and whether missing fields are tolerated), the `Equipment` enum and tokens, `exercise_performances` columns.

## 1. Cardio: library and equipment
- `master_exercises.trackingType TEXT NOT NULL DEFAULT 'STRENGTH'` (`STRENGTH`/`CARDIO`, exhaustive mappers). New muscle-group value **"Cardio"** (only for CARDIO exercises).
- New equipment tokens: `TREADMILL, STATIONARY_BIKE, ROWER, ELLIPTICAL, STAIR_CLIMBER, JUMP_ROPE`. Gym = all; Home: new "Cardio equipment" chips in the profile. No token = always available (outdoor walking/running, bodyweight intervals).
- Seed (only ADD; never rename existing), with the equipment each needs:
  - No equipment: Walking, Brisk Walk, Outdoor Run, Jogging, Hiking, Cycling (Outdoor), Bodyweight Intervals (HIIT), Jumping Jacks, Shadow Boxing, Stair Climbing (Stairs).
  - TREADMILL: Treadmill Walk, Incline Treadmill Walk, Treadmill Run, Treadmill Intervals.
  - ELLIPTICAL: Elliptical.
  - STATIONARY_BIKE: Stationary Bike, Spin Bike Intervals, Recumbent Bike.
  - ROWER: Rowing Machine.
  - STAIR_CLIMBER: Stair Climber (Machine).
  - JUMP_ROPE: Jump Rope.
  - New token POOL ("Swimming pool access"): Swimming.
  - Gym = all tokens (POOL is NOT assumed for Gym; it is a separate tick for both Gym and Home users).
  Coverage test: every profile has at least 4 cardio options (the no-equipment ones guarantee it).
- Custom exercises: the create sheet gains "Type: Strength / Cardio" (cardio hides compound/isolation and muscle chips).

## 2. Cardio in routines and logging
- Routine exercise model gains `kind` (STRENGTH default) and, for CARDIO, `minutes: Int` and `effort: CardioEffort { EASY, MODERATE, HARD }`; strength fields unused for cardio. Old routine JSON (no `kind`) must still load as STRENGTH (serialization defaults; test it).
- `exercise_performances` gains nullable `durationSec INTEGER`, `distanceMeters INTEGER` and `effort TEXT`. A cardio log is ONE row: setNumber 1, weight 0, reps 0, durationSec, optional distance, effort, rir NULL.
- Workout and editor show an optional distance field (km, one decimal) for cardio; distance never affects progression (time does).
- Editor: picker has a "Cardio" filter; a cardio item shows a minutes stepper (5-60, step 5) and effort chips instead of sets/reps/RIR.
- Workout: a cardio item shows "Target: 20 min, Easy", a minutes field (prefilled) and effort chips, one tick. No rest timer, no warm-ups, no Plates, no swap via AI (swap = local list of other available cardio exercises). Readiness line unchanged.
- Validation [H] from principles 6b for the editor too: 5-60 min, at most 1 cardio item per day, every day has strength work.

## 3. Cardio progression (local, pure, tested)
`prescribeCardio(lastLog?, routineItem, readiness, isDeload)`:
- No log: routine minutes and effort.
- Last completed at EASY or MODERATE with minutes >= target: `+CARDIO_PROGRESSION_PCT` (10 %) rounded to the nearest minute, at least +1, capped at `CARDIO_MAX_MINUTES` (45) and never above routine minutes × `CARDIO_MAX_GROWTH` (1.5).
- Last at HARD or below target: hold.
- Red: minutes × `CARDIO_RED_FACTOR` (0.7), effort one level easier; deload: same, and HARD -> EASY.
- Callout text like the strength callouts ("Up 2 min: 22 min easy", "Red: 14 min easy").

## 4. Where cardio is shown and excluded
- Excluded (by `trackingType`): volume, set counts for the progress bar (a cardio item counts as 1 item), PRs, e1RM, `sessionRirDelta`, weekly sets per muscle, warm-ups, loadable weights.
- Summary: cardio rows "Stationary Bike, 20 min, easy"; not in the volume hero.
- History card and detail: cardio rows "20 min, easy"; Exercise progress for cardio: minutes over time.
- Today: a "Cardio this week" line in the This week section: "<done> of <planned> min" where planned = the active routine's weekly cardio minutes (hidden if the routine has none). Caption once: "Small and steady counts."

## 4b. Strong import compatibility
The later `strong-import` spec maps Strong cardio rows (`Seconds` > 0 or `Distance` > 0, e.g. `Running (Treadmill)` -> Treadmill Run, `Walking` -> Walking) to cardio logs (durationSec = Seconds, distance in km -> meters, effort null). Make the cardio log model ready for that (effort nullable for imported rows).

## 5. Tests
- Migration (instrumented): `trackingType` default STRENGTH, new nullable columns.
- Old routine JSON loads; cardio items round-trip.
- `prescribeCardio` cases; cardio validation [H]; exclusions (volume, PR, RIR delta ignore a cardio row).
- Library coverage incl. at least 2 cardio options per profile; mappers for new enums.

## 6. Verification and report
Build, unit and instrumented tests, real counts, do not commit.

## 7. Owner emulator checklist (do NOT uninstall)
1. Editor: add "Stationary Bike 20 min easy"; a second cardio item on the same day is blocked.
2. Workout: log 20 min easy -> next session 22 min; Red day ~14 min easy.
3. Summary and History show cardio rows; volume unchanged; Today shows cardio minutes this week.
4. Home profile without cardio machines: only outdoor/bodyweight cardio offered.
