# Spec: set-weight-fill (later sets show set 1's weight in grey; tick logs it)

Run order: **UI-2** (after `routine-editor-polish`; commit it first). `/implement-spec docs/set-weight-fill-spec.md`.
Report to `docs/reports/set-weight-fill-report.md`. Schema change: **no**. No maths changes; logged values are the user's.

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change; `domain/` stays pure Kotlin; nothing in `data/ai/`.
- Never weaken or delete existing tests; if an existing test asserts behaviour this spec changes, STOP and list it first.
- Never a Gradle `connected*` task; install nothing on an emulator. Never change model strings; never read `local.properties`.
- Plan first. Names below come from a code read on 17 Nov (commit `ebdaf6b`).

## 1. Why
First-time exercise: the user types 12 kg in set 1 and sets 2-3 stay blank until set 1 is TICKED
(`WorkoutViewModel.onToggleSet` carries the weight forward only on tick, and only into blank rows). Owner wants the value visible at
once, in grey, and a tick on a grey row to log it, so a normal straight-sets exercise needs one weight entry.

## 2. What to build
- Pure function in `presentation/workout/WorkoutRowOps.kt`: `ghostWeightFor(rows: List<SetRowUiState>, setNumber: Int): String?`
  = the `kgText` of the nearest EARLIER row (lower set number, ticked or not) whose `kgText` is not blank, but only when this row's
  own `kgText` is blank and the row is not done. Otherwise null. So typing 14 into set 2 makes set 3's ghost 14; clearing set 1
  removes the ghosts below it.
- `WorkoutScreen.kt` weight field: when `kgText` is blank and a ghost exists, show the ghost as the placeholder in the disabled/
  secondary text colour (`AutoFitTheme.colors.TextDisabled` or the existing hint colour), real text stays Ink. Focusing the field
  and typing replaces it as usual. TalkBack: "Weight, 12 kilograms, from set 1".
- `onToggleSet`: if the row's `kgText` is blank and `ghostWeightFor` returns a value, write that value into the row's `kgText` and
  then run the existing `parseSetInput` path unchanged (so it is logged exactly like a typed value, with the same validation,
  rest timer, warm-up and carry-forward behaviour). The existing carry-forward stays.
- Bodyweight exercises (`allowBlankWeight`): **unchanged** (no ghost; a blank weight still means bodyweight only).
- Cardio rows, warm-up rows and `EditWorkoutScreen` (editing a finished workout): unchanged.
- Reps and RIR already pre-fill as real text (`buildInitialRows`): unchanged.

## 3. Tests
`ghostWeightFor`: set 1 typed -> sets 2 and 3 get it; set 2 typed differently -> set 3 follows set 2; own text present -> null;
done row -> null; nothing above -> null; set 1 cleared -> null. ViewModel: tick a ghost row logs 12 kg (repository fake receives
12) and the row shows "12" in normal colour afterwards; tick a blank row with no ghost -> WEIGHT error as before; bodyweight row
with set 1 = +10 shows no ghost and ticks as before.

## 4. Owner emulator checklist (SECOND emulator, emulator-5556)
1. Start a workout with a first-time weighted exercise (e.g. Dumbbell Curl). Type 12 in set 1: sets 2 and 3 show 12 in grey
   immediately, before any tick.
2. Tick set 1, set 2, set 3 without typing: all logged at 12 kg (check History after finishing). Grey turns to normal on tick.
3. Type 14 in set 2: set 3's grey changes to 14. Clear set 1: no grey above a typed value disappears wrongly.
4. A bodyweight exercise (e.g. Push-Up): no grey weights; ticking with a blank weight still works.
5. Untick a set: it is removed from the log as before.
6. Dark and light theme: grey is readable but clearly different from typed text.
