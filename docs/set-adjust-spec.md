# Spec: set-adjust (suggest a change for the remaining sets from the set just logged)

Run order: **4 of 9** (see `claude/spec-queue-2026-11-17.md`; commit the previous spec first).
`/implement-spec docs/set-adjust-spec.md`. Report to `docs/reports/set-adjust-report.md`. Schema change: **no**. No AI change.

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change; `domain/` stays pure Kotlin; nothing in `data/ai/`; all new numbers in `AutoFitConstants` (names given below).
- Never weaken or delete existing tests; if an existing test asserts behaviour this spec changes, STOP and list it first.
- Never a Gradle `connected*` task; install nothing on an emulator. Never change model strings; never read `local.properties`.
- Plan first: name the real classes and functions you will touch (the names below come from a code read on 17 Nov and may be off).

## 1. Why
AutoFit fixes every set before the workout starts. A set that turns out much harder or easier than planned changes nothing until
the next session. The set just logged is the most direct readiness signal the app has; using it within the session is what
RIR-based autoregulation means in practice.

## 2. Domain (pure, new file in `domain/overload/`, e.g. `SetAdjustment.kt`)
```kotlin
fun suggestSetAdjustment(
    loggedKg: Float, loggedReps: Int, loggedRir: Float?,   // the working set just ticked
    targetRir: Float, repMin: Int, repMax: Int,
    readiness: ReadinessLevel, isDeload: Boolean,
    remainingSets: Int, stepsAlreadyApplied: Int,
    loadable: LoadableSettings?                            // barbell: snap to loadable weights
): SetAdjustment?                                          // direction, newKg, reason
```
Constants: `SET_ADJUST_HARD_RIR_GAP = 1.0f`, `SET_ADJUST_EASY_RIR_GAP = 2.0f`, `SET_ADJUST_DOWN_PERCENT = -5.0f`,
`SET_ADJUST_UP_PERCENT = 2.5f`, `SET_ADJUST_MAX_STEPS = 2`.
Returns null when `remainingSets == 0`, `loggedKg <= 0`, or `stepsAlreadyApplied >= SET_ADJUST_MAX_STEPS`. Otherwise:
- **DOWN** when `loggedReps < repMin`, OR `loggedRir != null` and `loggedRir < targetRir - 1.0` (the same gap that makes
  readiness Red). New weight = logged x 0.95, rounded **down** to 1.25 kg (barbell: largest loadable weight not above it), and
  always at least one step below the logged weight. Reason: "That set was harder than planned."
- **UP** only when readiness is GREEN and not deload, `loggedRir != null`, `loggedRir >= targetRir + 2.0` and
  `loggedReps >= repMin`. New weight = logged x 1.025, rounded **up**, at least one step above. Reason: "That set was easier than planned."
- Otherwise null. DOWN wins if both could apply. Reps are never changed by a suggestion.

## 3. Workout screen (`WorkoutViewModel.onToggleSet` and the exercise UI state)
- After a WORKING set is ticked (not warm-ups, not cardio, not bodyweight with 0 kg, not edit mode), call the function with the
  values actually saved for that set. A non-null result is stored on that exercise's UI state (in memory only).
- UI: one line under that exercise's prescription card: "That set was harder than planned. Lower the remaining sets to 82.5 kg?"
  with **Apply** and **Dismiss**. Nothing changes without a tap. Min touch target 48 dp; TalkBack reads the sentence and both actions.
- **Apply**: every NOT-done set of that exercise gets the new kg text (reps and RIR untouched); the Plates sheet follows; the
  suggestion disappears; `stepsAlreadyApplied` + 1. A later set may suggest again (max 2 applied steps per exercise per workout).
- **set-weight-fill (commit c430602)**: Apply writes real kg text into the not-done rows, so no grey ghost is left to override it.
  A blank not-done row gets the new kg too. Use the existing `withRow`/`withField` helpers in `WorkoutRowOps.kt`; check with a
  ViewModel test that after Apply a later tick logs the applied weight, not set 1's ghost.
- **Dismiss**: no more suggestions for that exercise in this workout.
- Unticking the set that caused a pending suggestion removes it. A new tick replaces a pending suggestion.
- Simplified mode: only the reps rule can fire (no typed RIR), wording without "RIR". First-time exercises: allowed (it corrects a
  bad starting weight). Process death: a pending suggestion may be lost (acceptable; say so in the report).
- Nothing new is saved: the adjusted sets are logged as ordinary sets. Report in one paragraph how the next session's reference
  set and readiness treat a session that was adjusted down (e.g. 87.5 x 6 at RIR 0, then 82.5 x 6, 82.5 x 6), with the numbers;
  do not change those rules here.

## 4. Expected numbers (JVM tests)
| Case | Logged set | Target, range | Readiness | Expected |
|---|---|---|---|---|
| 1 | 87.5 x 6, RIR 0 | 1.5, 6-10 | Green | DOWN 82.5 (83.125 rounded down) |
| 2 | 87.5 x 6, RIR 0.5 (gap exactly 1.0) | 1.5, 6-10 | Green | null |
| 3 | 40 x 6, RIR blank | 1.5, 8-12 | Yellow | DOWN 37.5 (reps below range) |
| 4 | 40 x 10, RIR 4 | 1.5, 8-12 | Green | UP 41.25 |
| 5 | 40 x 10, RIR 3.5 (gap exactly 2.0) | 1.5, 8-12 | Green | UP 41.25 |
| 6 | 40 x 10, RIR 4 | 1.5, 8-12 | Yellow, Red, deload | null |
| 7 | 20 x 10, RIR 4 | 1.5, 8-12 | Green | UP 21.25 (at least one step) |
| 8 | 2.5 x 6, RIR 0 | 1.5, 8-12 | Green | DOWN 1.25; from 1.25 -> null (cannot go lower) |
| 9 | any, last set of the exercise | | | null |
| 10 | case 1 with 2 steps already applied | | | null |
| 11 | Barbell, bar 20, plates 20/10/5/2.5: 87.5 x 6 RIR 0 | 1.5, 6-10 | Green | DOWN 80 (largest loadable not above 83.125) |
ViewModel tests (existing fakes): Apply changes only not-done sets; Dismiss silences the exercise; untick clears; warm-up, cardio,
edit mode never suggest; simplified mode text has no "RIR".

## 5. Owner emulator checklist (second emulator only)
1. T1, curl prefilled 40 x 10: log set 1 as 40 x 10 RIR 0 -> prompt to lower to 37.5 -> Apply -> sets 2 and 3 show 37.5; set 1 unchanged.
2. Next exercise: log set 1 with RIR 4 on a Demo Green day -> prompt to raise; Dismiss -> no prompt after set 2.
3. Demo Red: an easy set gives no "raise" prompt.
4. Profile NEW: log reps below the range -> prompt without the word RIR.
5. Finish; History shows the sets as logged. Start T1 again and note what is prescribed (compare with the report's paragraph).
