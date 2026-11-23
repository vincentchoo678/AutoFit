# Spec: ui-polish-v2 (wording and layout fixes from the 23 Nov UI/UX review)

Supersedes the draft `docs/ui-polish-spec.md` (owner decisions 23 Nov: "do what you recommend"). `/ship-spec docs/ui-polish-v2-spec.md`.
Report: `docs/reports/ui-polish-v2-report.md`. Schema change: no. AI change: no. plan-review: no. Risk: low (wording and layout only).
Findings referenced by number from `docs/reports/ui-ux-review-report.md`.

## 0. Ground rules
CLAUDE.md applies. No prescription number, readiness decision or saved value changes. Simplified mode never shows RIR / e1RM / baseline.
Wording lives in presentation (ReasonText, TodayFormat, ReadinessPresentation, PrescriptionCallout). Every text change gets a JVM test.
If a rule below needs a behaviour change to be true, skip it, say why in the report (it goes to the next spec).

## 1. Why
The review found screens that say two things at once. Each item is a text or layout change.

## 2. Rules
1. (#1) Today caption `readinessSignalsCaption` and its simplified twin (`SimplifiedMode.kt:60`): when the check-in is the only signal, say
   "You said: <answer>" (+ ", heart rate not connected" when not connected). "Not enough data yet, loads held" only when nothing exists.
2. (#2) Readiness "Based on": a recent session with no typed effort (all PLANNED, or a beginner with no tap) reads
   "Last session: no effort typed (done as planned)". "No session in the last 7 days" only when there was no session.
3. (#3) Workout callout: one percentage. When `roundedNote` applies, the title is "Up 2.5%, rounded to 82.5 kg for your plates" and no second
   percentage appears in the reason line.
4. (#4) Workout exercise header under deload: append "today: <n> reps (deload)" to `targetSummary`.
5. (#5) Rest timer: "-5 s" / "+5 s"; TalkBack "Remove 5 seconds" / "Add 5 seconds".
6. (#6) Streak wording: one phrase, "fatigued days in a row", on the Readiness pill, the Readiness deload card, the Today deload insight and
   both Workout reason lines (`ReadinessScreen.kt:320`, `ReadinessPresentation.kt:39`, `TodayFormat.kt:51`, `ReasonText.kt:131,150`).
7. (#12) One streak number: every screen shows the assessment's `consecutiveReds` (includes today). The Workout reason gets that value
   passed in; where only the saved streak is known, show the phrase without a number ("Recovery session after fatigued days").
8. (#10) No data: when readiness is Yellow only because nothing is known (`hasData` false), the headline reads "No data yet: holding steady"
   instead of "Moderate fatigue", and the effect line agrees ("holding loads"). The Yellow default itself (rule 6) is unchanged.
9. (#13) Session detail: a set with `RirSource.PLANNED` shows "as planned" instead of "RIR x" (`WorkoutDetailScreen.kt:267`).
10. (#15) Today "This week": once the goal is passed, "16 workouts (goal 3)" instead of "16 of 3".
11. (#17) Routines: day cards full width (no half-width card with empty space; "+1 more" stays on the card's line).
12. (#18) Finish sheet: when more than half the sets are unticked, "Keep training" is the filled primary action and "Finish" the secondary.
13. (#19) "as planned" label under a ticked set: one step larger, aligned under the RIR value it explains.
14. (#20) Profile edit: top bar "Edit profile", no second page title.

Not in this spec (later): #11 long-streak guidance, #14 set-adjust prompt as an inline card, #16 duplicate active routine, #21 light/dark card
style, tick touch target 40 -> 48 dp. Behaviour items #7-#9 are in `docs/post-deload-spec.md`.

## 3. Expected text (JVM tests)
| # | Situation | Expected |
|---|---|---|
| 1 | RED, rhr null, rir null, check-in RUN_DOWN, not simplified | "You said: run down, heart rate not connected" |
| 1b | YELLOW, nothing known | "Not enough data yet, loads held" (unchanged) |
| 1c | same as 1, simplified | names the check-in; no "RIR" |
| 2 | last session 1 day ago, all sets PLANNED | "Last session: no effort typed (done as planned)" |
| 2b | no session in 7 days | "No session in the last 7 days" (unchanged) |
| 3 | GREEN +2.5 %, 80 kg -> 82.5 kg snapped | one line with "2.5%" and "82.5 kg"; no "3.1%" anywhere in the callout |
| 4 | deload, prescribed reps 4, range 6-10 | header contains "today: 4 reps (deload)" |
| 5 | rest controls | "-5 s", "+5 s"; content descriptions as rule 5 |
| 6 | streak 3 on all five texts | each contains "fatigued days in a row"; none contains "tough days" or "fatigued sessions" |
| 7 | assessment consecutiveReds 28 | Readiness and Workout both show 28 |
| 8 | hasData false | headline "No data yet: holding steady"; no "fatigue" |
| 9 | PLANNED set 65 x 4 | detail row "65 kg x 4, as planned"; no "RIR" |
| 10 | 16 workouts, goal 3 | "16 workouts (goal 3)"; 2 of 3 stays "2 of 3" |
| 12 | 10 of 11 unticked | primary "Keep training" |

## 4. End-to-end test
New `UiPolishFlowTest` (fresh-test): Demo Red, Today caption and Readiness "Based on" lines; rest timer "+5 s".

## 5. Owner checklist (-> `maestro/ui-polish-v2.yaml`)
Today after a run-down check-in says "You said: run down"; Readiness streak pill and Workout reason show the same number and phrase;
rest timer shows "+5 s"; Finish with most sets unticked offers "Keep training" first; Profile edit has one title.

## 5b. Screens that show this behaviour
Today, Readiness, Workout (callout, header, rest timer, finish sheet, set rows), Session detail, Routines, Profile edit.

## 5c. Must NOT show
"Not enough data yet" next to Fatigued; two percentages in one callout; RIR in simplified mode; "16 of 3".

## 6. Docs
user-guide (Today card and streak wording); design-changes only for rule 8 (no-data headline wording).

## 7. Report impact
Ch 5 evaluation: changes adopted from the heuristic review (which findings, which deferred, why).
