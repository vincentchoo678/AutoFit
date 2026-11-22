# Spec: done-as-planned (log a set exactly as prescribed with one tap, for every experience level)

Queue row: 7. Owner decision: weakness-patch plan #6 (adherence-by-design). `/ship-spec docs/done-as-planned-spec.md`.
Report: `docs/reports/done-as-planned-report.md`. Schema change: no. AI change: no. plan-review: no.

## 0. Ground rules
CLAUDE.md applies. No change to how a typed set is validated or saved, or to any prescription number.

## 1. Why
Code read 22 Nov: rows are prefilled with the prescribed weight (and reps where known), so beginners (simplified mode, no RIR) can
already log a planned set with one tick. Consistent/returning users must still type RIR on every set (`rirRequired = !simplified`
in `WorkoutViewModel` ~919), so "I did exactly what was planned" costs a tap and typing per set. Busy users drop logging.

## 2. Rule
- In non-simplified mode, ticking a set whose RIR field is EMPTY and whose weight and reps are the untouched prefilled
  prescription (`row.prescribedKg`/`prescribedReps` match the fields) fills RIR with the exercise's target RIR and saves the set,
  instead of showing the RIR error. A typed RIR always wins. A row whose weight or reps were edited still requires RIR (the set was
  not "as planned").
- The saved set records `rirSource = PLANNED` (new enum value in the existing column's enum; no schema change: the column is TEXT)
  so prescription accuracy (HIT/EASY/MISS) EXCLUDES these sets: an assumed RIR is not evidence. Readiness's RIR delta also ignores
  them (assumed RIR must not move readiness). If either exclusion needs a schema change, STOP.
- A small "as planned" label appears on such a ticked row; tapping the RIR field afterwards lets the user correct it (then
  `rirSource` becomes typed as usual).
- Beginners: unchanged (they already tick prefilled rows; effort tap stays optional).

## 3. Expected numbers (JVM tests)
| # | Situation | Expected |
|---|---|---|
| 1 | Consistent, row prefilled 60 × 8, RIR empty, target 2, tick | saved 60 × 8 RIR 2, rirSource PLANNED |
| 2 | same but weight edited to 62.5 | RIR error, nothing saved (unchanged behaviour) |
| 3 | same but RIR typed 1 | saved RIR 1, typed source (unchanged) |
| 4 | first-time exercise (no prescription), RIR empty | RIR error (unchanged) |
| 5 | session with 3 PLANNED sets + 1 typed | accuracy uses only the typed set; readiness RIR delta uses only the typed set |
| 6 | beginner (simplified) | unchanged behaviour |

## 4. End-to-end test (androidTest)
`DoneAsPlannedFlowTest`: Consistent profile, exercise with history, tick set 1 without typing: row shows done + "as planned".

## 5. Owner checklist (→ `maestro/done-as-planned.yaml`)
Consistent profile, a lift with history: tick set 1 without typing → done, label "as planned"; edit set 2's weight and tick
without RIR → RIR error shown; type RIR on set 2 → saved.

## 5b. Screens that show this behaviour
Workout set rows; History session detail (planned sets shown like any set); prescription-accuracy card (counts exclude planned sets).

## 5c. Must NOT show
"as planned" on a row whose weight/reps were edited; any change in beginner mode.

## 6. Docs
CLAUDE.md §4 one line (PLANNED RIR excluded from accuracy and readiness); PROJECT_STATE; design-changes DC 31; user-guide.

## 7. Report impact
Ch 4 4.6 UI (one sentence); Ch 5 section; FR (logging) adds "one-tap logging of a planned set".
