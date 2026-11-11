# Spec: workout-flex (remove an exercise during a workout; keep the template or update it)

Save as `docs/workout-flex-spec.md`. Run with `/implement-spec docs/workout-flex-spec.md`.
Report to `docs/reports/workout-flex-report.md`. Run order: after cardio, before strong-import (no schema change, so it can run any time before edit-workout).

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- Everything is LOCAL. No AI call, no AI payload change. This is the user editing their own routine by hand, so it is NOT an adherence revision (CLAUDE.md rule 8) and the AI structure checks (rule 9) do not apply; the routine editor's own validation does.
- No schema change expected (the in-progress workout state already persists for Resume; extend it, do not add tables). If a column turns out to be needed, stop and ask.
- Numbers (undo timeout etc.) in `AutoFitConstants.kt`. Domain stays pure Kotlin.
- Never weaken or delete existing tests.
- Plan first: how `WorkoutViewModel` holds the session exercise list, how Resume persists and restores it, how the in-session Swap works today (does it already change the routine silently? if so it moves to the new prompt), and which routine-editor validator can be reused on the domain side.

## 1. Remove an exercise during a workout
- Entry: the exercise header menu ("..." where Swap already is) gets **Remove exercise** (strength and cardio items).
- No set ticked yet: remove immediately, snackbar "Removed <name>" with **Undo** (`REMOVE_UNDO_MS` = 5000).
- One or more sets ticked: confirm dialog "Remove <name>? Its <n> logged sets will be discarded." (Remove in Fatigued / Cancel). No undo after confirming.
- A removed exercise: its rows and warm-ups disappear; nothing is saved for it; it leaves the progress bar total, volume, set counts, PRs and the adherence "done" count; a running rest timer started by it is cancelled (and its notification cleared).
- Removing the last remaining exercise is allowed; the screen shows "No exercises. Add exercises to continue." and Finish stays disabled until at least one set (or cardio log) is ticked, as today.
- Survives process death and Resume (the removed state is part of the persisted in-progress session).
- Quick workouts (no routine) get the same menu item; no template prompt (section 2).

## 2. Keep the template or update it
Applies only to a workout started from a routine day (routineId set) and only for **exercise-level** changes made in the session: removed, added (picker), swapped. Not: reordering, adding or deleting individual sets, changing reps or weights (too frequent, they would nag).

- Where: AFTER the workout is saved, on the summary screen, as a card under the stats (not a blocking dialog; logging never waits for this). Title "You changed today's workout", a short list ("Removed: Cable Fly", "Added: Dumbbell Curl", "Swapped: Barbell Row -> Seated Row"), two buttons: **Update routine** (primary) and **Keep original**. Leaving the screen without choosing = Keep original.
- **Keep original**: nothing in the routine changes. The saved workout keeps exactly what was done. (A removed exercise then counts as skipped in the weekly adherence measure, which is correct.)
- **Update routine**: rewrites ONLY that routine day, in place, in the same routine (same id; the user's own template, unlike an AI revision which becomes a new routine):
  - removed -> removed from the day;
  - swapped -> the new exercise takes the old one's position, sets, rep range and target RIR (never a weight: CLAUDE.md rule 7; routines hold no weights);
  - added -> appended; sets = number of ticked working sets clamped to 1-5 (2 if none), rep range = the exercise's library default (the editor's default for a new item), target RIR = routine default (`BEGINNER_TARGET_RIR` for NEW/SOME, else the usual default); cardio item: minutes = logged minutes clamped 5-60, effort = logged effort or EASY;
  - other days, the routine name and the active flag are untouched.
- The result must pass the routine editor's validation (cardio rules: 5-60 min, at most one cardio item a day, every day keeps strength work). If it would fail, the card shows the reason ("A day needs at least one strength exercise") and only **Keep original** is enabled. Never silently fix up.
- The card is skipped when: no exercise-level change; the routine or the day no longer exists or was edited after the session started (compare with the snapshot taken at session start); the workout was an edit of history (edit-workout spec never touches routines).
- After Update: snackbar "Routine updated". Next time that day is started it uses the new list; an exercise that is new to the routine follows the normal first-time rule (no auto weight, or its own history).
- The weekly adherence measure uses the routine as it is at that time (no change needed).

## 3. Tests (JVM)
- Remove with no ticked sets -> undo restores position, sets and rows; undo window expires.
- Remove with ticked sets -> needs confirm; sets discarded and not saved; removed from totals/progress/volume; rest timer cancelled.
- Remove last exercise -> Finish disabled until a set is ticked; resume restores the removed state.
- Template diff (pure function): removed, added, swapped (position kept), mixed, no change, reorder-only = no change, set-count-only = no change, cardio item added/removed.
- Apply update: swapped inherits sets/rep range/RIR and no weight; added defaults (strength and cardio); other days untouched; same routine id; validation failure (no strength left, second cardio) blocks Update.
- Card not shown: quick workout, deleted routine, routine edited after start, history edit mode.
- Keep original leaves the routine byte-identical.
- ViewModel: Update calls the repository save exactly once; Keep and dismiss call it zero times; no AI client or cache call anywhere.
- Compose smoke: remove dialog and summary card render.

## 4. Verification and report
Build, unit tests, instrumented tests (use `adb shell am instrument -w` if the Gradle connected task would uninstall the owner's app), real counts, do not commit.

## 5. Owner emulator checklist (do NOT uninstall)
1. Start a routine workout, open an exercise menu -> Remove exercise (no sets ticked): it disappears with Undo; tap Undo -> it returns.
2. Tick a set, Remove exercise -> confirm dialog; confirm; progress bar total drops by one.
3. Kill the app mid-workout, reopen, Resume: the removed exercise is still gone.
4. Also swap one exercise and add one, Finish -> summary shows "You changed today's workout" with all three lines.
5. Keep original -> open the routine: unchanged. Repeat a workout, Update routine -> that day changed, other days not.
6. Remove all strength exercises but keep one cardio item, Finish -> Update is disabled with the reason.
7. A quick workout (no routine): removal works, no card.
