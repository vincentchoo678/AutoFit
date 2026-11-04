# Spec: workout-refinements (collapsible warm-ups, rest defaults and 5 s steps, manual workout times, bottom Finish, completion animation)

Save as `docs/workout-refinements-spec.md`. Run with `/implement-spec docs/workout-refinements-spec.md`.
Report to `docs/reports/workout-refinements-report.md`. Run order: after smart-workout is committed, BEFORE rest-notification.

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- `domain/` pure Kotlin; ALL numbers in `AutoFitConstants.kt` (defaults) or `AppSettings` (user choices). No schema change (v8): workout start/end already live in `workout_logs.startedAtMillis` / `completedAtMillis`. No new dependencies (Material 3 `DatePicker` / `TimePicker` are in the existing Compose BOM).
- Never weaken or delete existing tests; tests that asserted the old 3:00 / 15 s values may be updated to the new constants (list them).
- Plan first: where the default rest is decided (compound 3:00 / isolation 1:30), the rest dialog, the in-app timer's -15/+15 buttons, "+ Add set (<rest>)", and every place that reads `startedAtMillis` / `completedAtMillis` (duration, History order, "Last done", week counts, readiness RIR age, resume).

## 1. Collapsible warm-ups
- The "Warm-up (not counted)" caption becomes a tappable header row, like a folder tab: chevron (down = open, right = closed) + "Warm-up" + Caption "<ticked>/<total> done, not counted". Tap toggles; the rows animate open/closed (`AnimatedVisibility`, 150 ms).
- Default: open. When the last warm-up of that exercise is ticked, it collapses automatically (user can reopen). Removing all warm-up rows hides the header.
- State is per exercise, in the Workout UiState (session only, survives rotation, not persisted).

## 2. Rest times
### 2.1 New defaults
- `AppSettings` gains `defaultRestCompoundSec = 120` and `defaultRestIsolationSec = 90` (constants `DEFAULT_REST_COMPOUND_SEC`, `DEFAULT_REST_ISOLATION_SEC`). They replace the old 3:00 / 1:30 for every NEW session row and for "+ Add set". Existing in-session edits keep working as now (edits are per set).
- Settings screen, section "Workout": "Default rest, compound" and "Default rest, isolation" steppers (±15 s, range 0:30-5:00).
- "+ Add set (<rest>)" uses the exercise's default from settings (shows "(2:00)" for compound by default).
### 2.2 Rest dialog
- The -/+ buttons change rest by `REST_ADJUST_STEP_SEC = 5` and repeat while held (press-and-hold, ~8 steps per second after a 400 ms delay). Range 0:00-10:00.
- When the set's rest is "No rest", the dialog shows a `PrimaryButton` "Add 2:00 rest" (the exercise's default from settings, label uses it) above the existing buttons; when a rest is set, the same slot shows `SecondaryButton` "Reset to 2:00" (hidden if already the default). "No rest" and "Apply to all sets" stay.
- Tapping a "No rest" divider opens the same dialog.
### 2.3 In-app rest timer
- Its -15 / +15 buttons become -5 / +5 (`REST_ADJUST_STEP_SEC`), same press-and-hold repeat. Skip unchanged.
- (The lock-screen notification in rest-notification keeps a single "+15s" action: one tap from the lock screen is more useful there. That spec reads its own constant `REST_NOTIFICATION_ADD_SEC = 15`.)

## 3. Manual workout times
### 3.1 At finish
- The Finish confirmation becomes a sheet: title "Finish workout?", the existing unticked-sets warning, then "Time" with two `ChoiceChip`s: **Automatic** (default; start = when the session started, end = now, shown as "18:05 - 19:12, 1 h 7 min") and **Set manually** -> a date field (Material 3 `DatePicker` dialog), a start time and an end time (Material 3 `TimePicker` dialogs). Then `PrimaryButton` "Finish".
- Validation (pure function `validateWorkoutTimes`, constants): end after start; duration between 1 minute and `MAX_WORKOUT_DURATION_HOURS` (6); end not in the future (allow 1 minute of clock skew); start not more than `MAX_BACKDATE_DAYS` (30) ago. Messages in Fatigued under the fields.
- Saving uses the chosen start/end for `startedAtMillis` / `completedAtMillis`.
### 3.2 Readiness with a backdated workout
- If the chosen START date is today, save the readiness assessment as now.
- If it is an earlier day, save NO readiness row (the assessment was made today and would be filed on the wrong day); comment WHY. The workout still counts in History, weeks, PRs and progression in its correct time position.
### 3.3 Editing later
- Workout detail "..." menu gains "Edit date and time": same fields and validation (start/end prefilled). Saving updates the two timestamps only. Readiness rows are not changed.
- This also lets the user log a past workout: Start an empty workout -> log sets -> Finish -> Set manually.
### 3.4 Effects to check (no code change expected, verify in the plan)
History order, month grouping, calendar, week counts, "Last done", Up next, the RIR signal age (7 days) and resume detection all derive from these timestamps, so they follow the edit. The "last completed session" for readiness should be the one with the latest `completedAtMillis` (a backdated workout does not become "last"). Say in the report if any of them needed a change.

## 4. Finish button, completion animation, deload wording
### 4.1 Finish button at the bottom
- After the last exercise, the bottom of the workout list is: `SecondaryButton` "Add exercises", then `PrimaryButton` "Finish workout", then `TextAction` "Cancel workout" (Fatigued). The top-bar "Finish" stays. Both open the same Finish sheet (section 3.1).
- Hidden in reorder mode (as the other bottom actions are).
### 4.2 Completion animation (Summary entry)
Minimal and monochrome, matching the design system. Compose animation APIs only, no new dependency, no confetti.
1. 0-600 ms: on the white screen, an Ink ring (64 dp, 3 dp stroke, round cap) draws clockwise from 12 o'clock (`Animatable` 0->360 deg sweep, FastOutSlowIn).
2. 600-850 ms: a check mark draws inside the ring (path trimmed 0->1).
3. 850-1500 ms: the ring + check shrink and move up into the header position while fading out, and the Summary content fades in and slides up 16 dp (staggered: title, hero, stats, list; 60 ms apart). The total-volume hero number counts up from 0 to its value (ease-out, 700 ms, formatted with `formatVolume` on every frame).
4. If the workout has at least one PR (existing `detectPersonalRecords`), an Ink `InfoChip` "<n> new PR(s)" pops in under the stats (scale 0.85->1 with a slight overshoot spring) at the end.
- One confirm haptic when the check completes (`HapticFeedbackType.LongPress`, or the platform CONFIRM constant on API 30+ via the view).
- Tap anywhere to skip to the final state. Plays once per finished workout (not again on rotation or when the Summary is reopened from History/back stack: keep a "played" flag in the ViewModel/SavedStateHandle).
- **Reduced motion:** if the system animator duration scale is 0 (Developer options or the accessibility "Remove animations"), skip straight to the final state, no count-up.
- Keep the animation code in one small composable (`presentation/summary/CompletionAnimation.kt`) with a `@Preview` of the final state, and the timing values as named constants in that file (UI timing, not algorithm thresholds).
### 4.3 Deload wording on the workout readiness line
The readiness line under the top bar says "Red, deload" (not "Red, reduce load") when the session's assessment `isDeload` is true, so it matches the exercise callouts.

## 5. Tests (JVM)
- Rest defaults from settings for compound / isolation; "+ Add set" label.
- Rest adjust: 5 s steps, clamped to 0:00-10:00; "Add 2:00 rest" from No rest; "Reset to" hidden at default.
- Warm-up collapse: toggles; auto-collapse on the last tick; header hidden with no rows.
- `validateWorkoutTimes`: each rule and boundary (exactly 6 h, 1 min, 30 days, future end, end before start).
- Backdated finish saves no readiness row; same-day manual finish saves one.
- Settings round-trip for the two new fields.
- Readiness line text: Red + deload -> "Red, deload"; Red without deload -> unchanged.
- PR count for the summary chip (0 -> hidden, 1 -> "1 new PR", 3 -> "3 new PRs").
- Count-up value function (pure: progress 0 -> 0, 1 -> total, monotonic) and the "reduced motion -> final state" decision.

## 6. Verification and report
Build + unit tests, real results, do not commit. Report: files, tests updated for new constants, the section 3.4 check, test counts.

## 7. Owner emulator checklist
1. Barbell lift: tap "Warm-up" to collapse/expand; tick all warm-ups -> it collapses by itself.
2. New workout: compound sets show 2:00 rest, isolation 1:30; "+ Add set (2:00)".
3. Rest dialog: -/+ in 5 s steps, hold to repeat; set No rest -> "Add 2:00 rest" restores it; change Settings default to 2:30 -> next workout uses 2:30.
4. In-app timer -5 / +5.
5. Finish -> Set manually -> yesterday 18:00-19:00 -> History shows it under yesterday, duration 1 h, no readiness change today.
6. Workout detail -> Edit date and time -> change the end time -> duration updates; invalid times show messages.
7. Scroll to the bottom of a workout: "Finish workout" button opens the same Finish sheet.
8. Finish: ring draws, check appears, one haptic, summary slides in, volume counts up; with a PR the "new PR" chip pops in. Tap during it -> jumps to the end. Rotate on the summary -> no replay.
9. Developer options -> Animator duration scale off -> finishing shows the summary directly.
10. On a deload day the readiness line says "Red, deload".
