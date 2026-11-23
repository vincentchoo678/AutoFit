# Spec: ui-polish (quick wins from the 23 Nov UI/UX review)

**SUPERSEDED (23 Nov) by `docs/ui-polish-v2-spec.md`. Do not run this draft.**

**Status: DRAFT, not queued.** Built from the quick wins (#1-#6) in `docs/reports/ui-ux-review-report.md`. The owner ticks the items to keep,
then queues it. `/ship-spec docs/ui-polish-spec.md`. Report: `docs/reports/ui-polish-report.md`. Schema change: no. AI change: no.
plan-review: no.

## 0. Ground rules
CLAUDE.md applies. Wording and layout only: no prescription number, readiness decision or saved value changes. Beginner wording rule:
simplified mode never shows RIR / e1RM / baseline. Wording lives in presentation (ReasonText, TodayFormat, ReadinessPresentation).

## 1. Why
The review found screens that say two different things at once (reason vs effect, two percentages, units missing). Each item is a
text or layout change with a JVM wording test.

## 2. Rules (tick to keep)
- [ ] 1. Today caption (`readinessSignalsCaption`, and its simplified twin): when the check-in is the only signal, say
      "You said: <answer>" (+ ", heart rate not connected"); "Not enough data yet, loads held" only when nothing exists at all.
- [ ] 2. Readiness "Based on": a recent session with no typed effort (all PLANNED, or beginner with no tap) reads
      "Last session: no effort typed (done as planned)"; "No session in the last 7 days" only when there was no session.
- [ ] 3. Workout callout: one percentage. "Up 2.5%, rounded to 82.5 kg for your plates" when LOADABLE_SNAP changes the result.
- [ ] 4. Workout exercise header: under deload, append "today: <n> reps (deload)".
- [ ] 5. Rest timer buttons: "-5 s" / "+5 s"; TalkBack "Remove 5 seconds" / "Add 5 seconds".
- [ ] 6. Streak wording: one phrase on the Readiness pill, the Readiness deload card, the Today deload insight and the Workout callout
      (owner picks: "fatigued days" or "fatigued sessions"). Files: `ReadinessScreen.kt:320`, `ReadinessPresentation.kt:39`,
      `TodayFormat.kt:51`, `ReasonText.kt:131,150`.

## 3. Expected text (JVM tests)
| # | Situation | Expected |
|---|---|---|
| 1 | RED, rhr null, rir null, checkIn RUN_DOWN, not simplified | caption "You said: run down, heart rate not connected" |
| 1b | YELLOW, nothing | caption "Not enough data yet, loads held" (unchanged) |
| 2 | last session 1 day ago, all sets PLANNED | "Last session: no effort typed (done as planned)" |
| 3 | GREEN +2.5%, 80 kg -> 82.5 kg snapped | one line containing "2.5%" and "82.5 kg"; no "3.1%" |
| 4 | deload, reps 4, range 6-10 | header contains "today: 4 reps (deload)" |
| 5 | rest controls | texts "-5 s", "+5 s"; content descriptions as above |
| 1c | RED, checkIn RUN_DOWN, simplified | simplified caption names the check-in, contains no "RIR" |
| 6 | redStreak 3 on Readiness pill, deload card, Today insight, Workout callout | the same chosen phrase in all four texts |

## 4. End-to-end test
Extend `WhyThisWeightFlowTest` or a new `UiPolishFlowTest`: Demo Red, Today caption and Readiness "Based on" lines.

## 5. Owner checklist (-> `maestro/ui-polish.yaml`)
Check-in run down on a no-heart-rate profile: Today card says "You said: run down"; Readiness "Based on" says what was used; a Consistent
workout with a snapped weight shows one percentage; rest timer shows "+5 s".

## 5b. Screens that show this behaviour
Today (readiness card, deload insight), Readiness (Based on, streak pill, deload card), Workout (callout, exercise header, rest timer).

## 5c. Must show
"You said: run down" on Today after a run-down check-in; "+5 s" on the rest timer.

## 5d. Must NOT show
"Not enough data yet" next to Fatigued; two different percentages in one callout; RIR in simplified mode.

## 6. Docs
user-guide (Today card wording), design-changes only if the owner changes the streak wording rule.

## 7. Report impact
Ch 5 evaluation: changes adopted from the heuristic review.
