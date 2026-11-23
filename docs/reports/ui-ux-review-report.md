# ui-ux-review report

stacked on: spec/roborazzi-screenshots (not on evidence-pack, which is stopped)

Spec: `docs/ui-ux-review-spec.md`. Review only: **no file under `app/` changed** (gate below). Run by autopilot 23 Nov 16:03-16:20.
Stage 2 (failing tests) skipped: review-only spec, no tests.

## Method
- Device screenshots (14 files) on AutoFit_Fresh with Maestro CLI `takeScreenshot` into `docs/reports/screens/ui-review/`: Today (device, Red from
  the check-in), Readiness (Red from the check-in), Workout Consistent (start, mid-session with rest timer and set-adjust), Finish sheet,
  summary, History, session detail, Routines, Profile, Profile edit, Workout beginner (start). Consistent profile; beginner via
  `common/set-profile.yaml` SOME and back to CONSISTENT. Routine built earlier by hand (no AI). No clearState, demo Off.
- Reused, not duplicated: the 34 Roborazzi images in `app/src/test/screenshots/` (Today Green/Yellow/Red/deload/no data, Readiness Green /
  check-in Red / beginner hold, Workout card reason / based on / beginner, Summary, History list, Progress, Routine editor, Settings; light
  and dark). These cover the light/dark pairs the spec asks for (Today, Workout, Progress).
- Every image was opened and reviewed against the spec's seven criteria; each finding was checked in the Compose / presentation code
  (file named below) and against CLAUDE.md §4 and the beginner-wording rule.
- Not captured: the check-in sheet (today's check-in was already answered by the smoke flows, so tapping Start went straight to the
  Workout; that shot is kept as `workout-deload-start.png`, and clearing the answer would need app-data changes); onboarding (not
  reachable without clearState). Both are noted, not guessed.

## Top 5 (biggest user impact)
1. A deload set done exactly as planned immediately says "That set was harder than planned. Lower the remaining sets?" (needs owner decision).
2. Beginner Workout says "Red, holding weights today" while the card cuts the weight 20% and fewer reps (needs owner decision).
3. A Red that comes only from the check-in shows "Not enough data yet, loads held" on Today: wrong reason, wrong effect.
4. Readiness says "No session in the last 7 days" right after a session (an all-"as planned" session gives no typed effort).
5. "Adjusted to the 6-10 rep range" while the reps are prefilled at 4 (deload) - the label contradicts the numbers (needs owner decision).

## Findings (ranked; quick wins first)

### Quick wins (High impact, Small effort)
| # | Screen | Problem (what the user experiences) | Suggested change | Impact | Effort | File | Screenshot | Tick |
|---|---|---|---|---|---|---|---|---|
| 1 | Today readiness card | Red from the check-in only: the caption says "Not enough data yet, loads held", but the card says Fatigued / deload. Reason and effect are both wrong. | Add a check-in branch: "You said: run down" (and "heart rate not connected" when relevant). Never say "loads held" on a Red that cuts load. | H | S | `presentation/today/TodayFormat.kt:32` (`readinessSignalsCaption`); simplified twin `common/SimplifiedMode.kt:60` | `ui-review/today-checkin-red-device.png` | [ ] |
| 2 | Readiness "Based on" | Right after a workout of untouched ("as planned") sets, it says "No session in the last 7 days". The user just trained. | Word the no-typed-effort case: "Last session: no effort typed (sets done as planned)". Distinguish "no session" from "no typed RIR". | H | S | `presentation/readiness/ReadinessPresentation.kt:153` | `ui-review/readiness-checkin-red-device.png` | [ ] |
| 3 | Workout callout (expanded) | "Up 3.1% from 80.0 kg" above "Up 2.5%: you're recovered...". Two percentages for one change. | Show the rule and the result once: "Up 2.5%, rounded to 82.5 kg for your plates". | M | S | `presentation/workout/PrescriptionCallout.kt`, `presentation/workout/ReasonText.kt` | `app/src/test/screenshots/workout_based_on_light.png` | [ ] |
| 4 | Workout set table | Header says "4 sets of 6-10 reps at RIR 1.5" while a deload prescribes 4 reps. | Under deload, add "today: 4 reps (deload)" to the header line. | M | S | `presentation/workout/WorkoutScreen.kt` (exercise header line) | `ui-review/workout-consistent-start.png` | [ ] |
| 5 | Rest timer | "-5 / +5" with no unit. | "-5 s" / "+5 s" and TalkBack "Remove 5 seconds" / "Add 5 seconds". | M | S | `presentation/workout/WorkoutScreen.kt:1313-1319` (`HoldText`) | `ui-review/workout-consistent-mid.png` | [ ] |
| 6 | Readiness / Workout / Today wording | The same streak is "28 fatigued sessions in a row" (Readiness pill), "27 tough days in a row" (Workout), "Two red days in a row triggers a full deload" (Readiness deload card) and "Two red flags in a row: your next session is a deload" (Today insight). Four phrasings, two numbers. | One phrase everywhere ("fatigued days" or "fatigued sessions"); see #12 for the number. | M | S | `presentation/readiness/ReadinessScreen.kt:320`, `presentation/readiness/ReadinessPresentation.kt:39`, `presentation/today/TodayFormat.kt:51`, `presentation/workout/ReasonText.kt:131,150` | `ui-review/readiness-checkin-red-device.png`, `ui-review/workout-consistent-start.png` | [ ] |

### Needs owner decision (behaviour, numbers or wording rules; not a UI fix)
| # | Screen | Problem | Suggested direction | Impact | Effort | File | Screenshot | Tick |
|---|---|---|---|---|---|---|---|---|
| 7 | Workout set-adjust | Ticking a deload set exactly as prescribed (65 kg x 4, RIR 1.5, "as planned") triggers "That set was harder than planned. Lower the remaining sets to 60 kg?". The deload's 70% reps (4) fall below the rep-range minimum (6), so the reps rule reads it as a miss. | Set-adjust should compare against the session's prescribed reps (or skip the reps rule) on a deload. Changes in-session suggestions: owner decision + spec. | H | S-M | `domain/overload/SetAdjustment.kt:26` (`suggestSetAdjustment`), call in `presentation/workout/WorkoutViewModel.kt` (tick) | `ui-review/workout-consistent-mid.png` | [ ] |
| 8 | Workout (beginner) | Readiness line "Red, holding weights today" but the card says "Recovery session... -20% and fewer reps" and prefills 47.5 kg (last 65). The beginner hold and the deload disagree. | Check the beginner hold vs deload path when the last session was itself a deload; one message, one number. | H | M | `presentation/workout/PrescriptionCallout.kt:130`; `domain/overload/BeginnerProgression.kt` | `ui-review/workout-beginner-start.png` | [ ] |
| 9 | Workout (beginner) | Label "Adjusted to the 6-10 rep range" while reps are prefilled at 4. | Rep-range re-base and deload reps conflict; decide which wins and word it. | H | M | `presentation/workout/PrescriptionCallout.kt:81` | `ui-review/workout-beginner-start.png` | [ ] |
| 10 | Today (no data) | Headline "Moderate fatigue" + "Hold load, add one rep" + "Not enough data yet, loads held": the user is told they are fatigued when the app knows nothing, and two effects disagree. | Keep the Yellow default (rule 6) but word it as "No data yet: holding steady". Wording rule change. | H | S | `presentation/readiness/` headline (`stateHeadline` / `prescriptionHeadline`), `today/TodayFormat.kt:45` | `app/src/test/screenshots/today_no_data_light.png` | [ ] |
| 11 | Readiness / Today | A very long red streak ("28 fatigued sessions in a row") is shown with no next step beyond "Start deload session". | Add guidance for long streaks (rest day, check heart-rate data). Content decision. | M | M | `presentation/readiness/ReadinessScreen.kt` | `ui-review/readiness-checkin-red-device.png` | [ ] |
| 12 | Readiness vs Workout | The streak count differs by one between screens (28 vs 27) on the same morning. | Decide whether "in a row" counts today; use one number. | M | S | `ReadinessScreen.kt:320` (`consecutiveReds`), `ReasonText.kt:131` (`redStreak`) | as #6 | [ ] |
| 13 | Session detail | A set done "as planned" shows "RIR 1.5" like a typed value. | Show "as planned" instead of the assumed RIR (done-as-planned follow-up, review note 7). | L | S | `presentation/history/WorkoutDetailScreen.kt:267` | `ui-review/session-detail.png` | [ ] |

### Other UI findings
| # | Screen | Problem | Suggested change | Impact | Effort | File | Screenshot | Tick |
|---|---|---|---|---|---|---|---|---|
| 14 | Workout set-adjust prompt | The prompt appears above the set table and pushes every row down (layout jump mid-set); "Apply / Dismiss" are equal plain text actions. | Show it as a small card under the ticked row; make "Apply" the filled action. | M | M | `presentation/workout/WorkoutScreen.kt` (set-adjust block) | `ui-review/workout-consistent-mid.png` | [ ] |
| 15 | Today "This week" | "16 of 3" when more workouts than the goal. | "16 workouts (goal 3)" once the goal is passed. | L | S | `presentation/today/TodayScreen.kt:360` | `ui-review/today-checkin-red-device.png` | [ ] |
| 16 | Routines | The active routine appears twice (header block and list card), both marked "Active". | Keep the header block; in the list, show a small "Active" chip only. | M | M | `presentation/routine/RoutineSelectionScreen.kt` (`RoutineHomeContent`) | `ui-review/routines.png` | [ ] |
| 17 | Routines | Day card is half width with empty space beside it; "+1 more" wraps onto its own line. | Full-width day cards (or a 2-column grid only when there are 2+ days). | L | S | `presentation/routine/RoutineSelectionScreen.kt` | `ui-review/routines.png` | [ ] |
| 18 | Finish sheet | With 10 of 11 sets unticked, the filled primary is still "Finish" (discarding 10 sets). | When most sets are unticked, make "Keep training" the filled action. | M | S | `presentation/workout/WorkoutScreen.kt` (finish sheet) | `ui-review/finish-sheet.png` | [ ] |
| 19 | "as planned" label | Small grey text under the tick, easy to miss, and it sits right above the rest timer bar. | Slightly larger, aligned under the RIR value it explains. | L | S | `presentation/workout/WorkoutScreen.kt` (`SetRow`) | `ui-review/workout-consistent-mid.png` | [ ] |
| 20 | Profile edit | Two titles: top bar "Profile" and page title "Your profile". | Keep one (top bar "Edit profile", no big title) or drop the bar title. | L | S | `presentation/profile/ProfileSetupScreen.kt:140` | `ui-review/profile-edit.png` | [ ] |
| 21 | Today light vs dark | "Up next" is a solid black card in light mode but an outlined card in dark mode; the strongest card in light mode is not the readiness card. | Same card style in both themes; decide which card leads. | L | S | `presentation/today/TodayScreen.kt` (`InkCard`) | `app/src/test/screenshots/today_green_light.png` vs `_dark` | [ ] |

Accessibility check (Compose code): every icon-only button found has a `contentDescription` ("Workout options", "Routine options",
"Folder options", "New folder", "Exercise options"); no gap found. Touch targets: the tick is 40 dp around a 24 dp circle
(`WorkoutScreen.kt` `TickCircle`), under the 48 dp guideline: listed for the owner, not as a finding row (layout risk).
Flow: open app -> logged and finished workout = Start workout, (check-in tap), tick sets, Finish, Finish = 4 taps + 1 per set; no dead ends seen.

## Gate
`git diff --stat master -- app/` on this branch shows only the stacked specs' changes (done-as-planned, roborazzi), none from this spec:
`git diff --stat spec/roborazzi-screenshots -- app/` is **empty**:
```
spec/roborazzi-screenshots..HEAD -- app/:
(end)
```
`git status --short app/` was empty too. Unit tests: inherited result, the full `testDebugUnitTest` of 23 Nov 15:53 (1,566 green) on the
same app code; nothing was re-run for this review-only spec.

**Owner exception (23 Nov 16:18, in chat):** after the review, the owner asked to fix `BeginnerRedHoldFlowTest` line 162 and commit it on
this branch, so the branch now has one file under `app/` that is NOT part of the review (commit 36b0f62).

## Pre-approved test edits
- `app/src/androidTest/java/com/autofit/ui/BeginnerRedHoldFlowTest.kt:162` (now 163): match "you're not feeling your best today" instead of
  "You're ...": why-this-weight replaced the Workout sentence on purpose with "Same weight and reps: you're not feeling your best
  today." (`ReasonText.kt:145`). CLAUDE.md §8 UI-text assertion; the owner approved it in chat. Verified: the 16:19 run shows
  `com.autofit.ui.BeginnerRedHoldFlowTest:.` (pass).

## Draft spec
`docs/ui-polish-spec.md` (status DRAFT, not queued) from quick wins #1-#6.

## Review
spec-reviewer (sonnet): FINDINGS, no must-fix. Fixed: (1) `checkin-sheet.png` showed the Workout, renamed `workout-deload-start.png`
and the Method text corrected; (2) finding #6 now quotes all four phrasings with their files; (3) ui-polish-spec got expected rows for rule
6 and the simplified caption; nit 5 row 11 set to review; nit 6 screens list added; nit 7 gate wording says "inherited". Not changed: nit
4 (`SetAdjustment.kt:26` is the `fun suggestSetAdjustment(` line).

## Write-up
Ch 5: heuristic review (Nielsen-style criteria from the spec), 21 findings, 6 quick wins, 7 owner decisions. Queue log line only.
