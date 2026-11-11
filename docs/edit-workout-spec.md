# Spec: edit-workout (re-open a finished workout in the same screen as a live session)

Save as `docs/edit-workout-spec.md`. Run with `/implement-spec docs/edit-workout-spec.md`.
Report to `docs/reports/edit-workout-report.md`. Run order: after beginner-effort.

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- **Reuse the Workout screen and its row/exercise composables** in an edit mode; do not build a second workout UI (consistency is the requirement). Shared logic goes into the existing ViewModel/state or a small shared state holder, not copied.
- No schema change expected. No new dependencies. No AI calls in edit mode.
- Never weaken or delete existing tests.
- Plan first: how `WorkoutViewModel` builds a session and saves sets, how resume rebuilds ticked rows from logged sets (reuse it), and the Workout detail screen's menu.

## 1. Entry points
- Workout detail "..." menu: **Edit workout** (above "Edit date and time" and "Delete").
- History card long-press menu: Edit workout (optional if cheap).
- Imported workouts and quick workouts are editable too.

## 2. Edit mode (same screen, these differences only)
- Top bar: title "Edit workout", subtitle "<day name>, <date>"; actions **Save** (primary) and back = Cancel. No running clock (shows the workout's duration), no progress bar.
- Rows exactly as in a live session (Set | Previous | kg / +kg | Reps | RIR or the beginner layout | tick), all logged sets shown ticked; the user can change values, untick (= remove that set on save), add sets, swipe-delete sets, add exercises (picker), remove an exercise, reorder exercises, swap an exercise (LOCAL list only, never the AI, never the cache).
- Cardio items: minutes, distance, effort editable. Beginners: the Easy/Good/Hard tap editable.
- Not in edit mode: rest timers and notifications, warm-ups, prescription callouts and loadable-weight snapping (they belong to a live session), readiness re-assessment, the completion animation.
- "Previous" column shows the session BEFORE this workout for that exercise (not the workout itself).
- Times: a "Date and time" row at the top opens the existing edit-times sheet (same validation).

## 3. Saving
- Validation: at least one ticked working set or one cardio log; otherwise the Save button is disabled with the caption "A workout needs at least one set. To remove it, delete the workout."
- One database transaction: replace this workout's performances with the edited ticked sets (renumbered 1..n per exercise), update times if changed. `startedAtMillis` unchanged unless edited; `routineId`, `importSource` and `importBatchId` kept.
- **Readiness rows are not changed** (comment WHY: the saved assessment is the one made before that workout; derived values such as the next readiness RIR signal, PRs, volume, history and progress charts read the sets live and update automatically).
- Cancel with changes -> "Discard changes?" (Discard in Fatigued / Keep editing).
- After saving: back to Workout detail, which shows the new values; a small snackbar "Workout updated".

## 4. Tests
- JVM: edit-state built from logged sets (all ticked, ordered); untick -> removed on save; add set; delete exercise; renumbering; validation (empty -> blocked); times unchanged unless edited; ids/import fields kept; no readiness save; no AI or cache call on swap in edit mode; "Previous" uses the earlier session.
- ViewModel test: Save calls the repository replace exactly once with the expected sets; Cancel with no changes saves nothing.
- DAO (instrumented): replace-in-transaction leaves no partial state when an insert fails.
- After an edit that raises a set above the old best, the PR detection marks it (history test).

## 5. Verification and report
Build, unit and instrumented tests, real counts, do not commit.

## 6. Owner emulator checklist
1. History -> a workout -> Edit workout: same look as a live workout, all sets ticked.
2. Fix a typo (80 -> 82.5 kg), add a set, untick one, Save -> detail shows the changes; the progress chart and PRs update.
3. Edit an imported Strong workout the same way.
4. Swap an exercise in edit mode -> only the local list appears (no "Suggested by AI").
5. Change something and press back -> "Discard changes?".
6. Next live workout of that exercise: "Previous" and the prescription use the corrected values.
