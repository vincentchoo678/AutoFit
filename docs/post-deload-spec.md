# Spec: post-deload (the session after a deload starts from the pre-deload weights; deload sets stop looking like misses)

Queue: run before ui-polish-v2 (no dependency between them). Owner decision: 23 Nov (ui-ux-review findings #7, #8, #9, "do what you recommend").
`/ship-spec docs/post-deload-spec.md`. Report: `docs/reports/post-deload-report.md`. Schema change: **no**. AI change: no. plan-review: no.
**HIGH-RISK** (changes prescription inputs and an in-session suggestion): spec-reviewer runs on opus.

## 0. Ground rules
CLAUDE.md in full. `domain/` stays pure Kotlin. No new constant unless named here. If the plan finds that a Room schema change is needed,
STOP (real stop, not auto-decide). Existing prescription tests must stay green unchanged, except tests that assert the post-deload
behaviour this spec replaces: list each one in the report under "Auto-decided changes" with old -> new.

## 1. Why (found by the 23 Nov UI/UX review, confirmed in code)
A deload logs lighter sets with 70 % of the reps (`DELOAD_VOLUME_MULTIPLIER`), so its reps fall below the routine's rep range. The next
session treats that deload as the reference:
- Weighted path (`BodyweightOverload.kt` ~208-220): the last set is below `repMin`, so `rebaseIntoRange` re-estimates the weight from the
  deload set. A user who was at 80 kg x 8 and deloaded to 65 x 4 comes back at about 59 kg: the deload compounds instead of ending.
  The card says "Adjusted to the 6-10 rep range" (review #9).
- Beginner path: `topSetBelowRange` sees the deload sets as a miss, `prescribeBeginner` returns null, and the re-base path then applies the
  Red/deload cut, ignoring `holdOnRed`. The beginner sees "Red, holding weights today" over a card that cuts 20 % (review #8), which breaks
  the beginner-red-hold rule (CLAUDE.md §4 exception, 22 Nov).
- In-session: ticking a deload set exactly as prescribed (65 x 4) triggers "That set was harder than planned" because
  `suggestSetAdjustment` compares the reps with `repMin` (review #7).

## 2. Rule
2.1 **Deload session.** A previous session counts as a deload session when the `readiness_history` row for its date has flag RED and
`consecutiveRedFlags >= CONSECUTIVE_RED_FLAGS_FOR_DELOAD` (the same test `CalculateProgressiveOverloadUseCase` uses at line ~101). No row
for that date = not a deload session. One helper in `domain/` (for example `isDeloadSession(row)`), used everywhere below.
2.2 **Reference after a deload.** When building `previousSets` / the `PerformanceLog` for an exercise, skip that exercise's deload sessions
and use its most recent non-deload session. If every earlier session of the exercise was a deload, or there is none, keep today's
behaviour. Applies to the weighted path, the reference set, the beginner path and the bodyweight reps path alike.
2.3 **Days since last session** (long-break rule) still counts from the most recent session of any kind, the deload included: the user
trained that day.
2.4 **A second deload in a row** is computed from the pre-deload reference too (80 kg -> 64 kg, then snap), never stacked on the last deload.
2.5 **Beginner hold in the re-base path.** `prescribeRebased` with readiness RED and `holdOnRed` true holds the re-based weight and reps
(MAINTAIN, beginner-hold rationale), as `prescribeBeginner` does. (After 2.2 this path is rare, but it must not cut.)
2.6 **In-session set adjustment.** `suggestSetAdjustment` gets `prescribedReps: Int? = null`. On a deload day the reps test is
`loggedReps < prescribedReps` (when non-null), otherwise `loggedReps < repMin` as today. `WorkoutViewModel` (~935) passes the row's
prescribed reps for today. Nothing else in that function changes.

## 3. Expected numbers (JVM tests)
Machine chest press, range 6-10, target RIR 1.5, step 2.5 kg, user CONSISTENT unless stated. Session A (5 days ago, Green day): 80 kg x 8, 8, 7.
Session B (2 days ago, deload day: readiness row RED, streak 2): 65 kg x 4, 4, 4.
| # | Today | Expected |
|---|---|---|
| 1 | Green | Same recommendation as the same history with session B removed (except days-since = 2). No `rebasedFrom`, no "Adjusted to the" title. |
| 2 | Yellow | Same as #1 with Yellow. |
| 3 | Red, saved streak 2 (deload again) | Deload computed from session A: 80 x 0.8 = 64 -> snapped per existing rule; not from 65. |
| 4 | Green, user SOME simplified | Beginner progression from session A's top sets (not null, not re-based). |
| 5 | Red from check-in only, user SOME simplified | MAINTAIN at 80 kg, beginner-hold rationale; readiness line "Red, holding weights today" now matches the card. |
| 6 | Session B has no readiness row | Today's behaviour (B is the reference). |
| 7 | Only session B exists | Today's behaviour. |
| 8 | Long break: A 40 days ago, B 30 days ago, Green | Reference A; long-break rule measured from B (30 days) -> -10 % per existing rule. |
| 9 | Set adjust: deload day, logged 65 x 4, RIR null, prescribedReps 4, repMin 6 | null (no prompt). |
| 10 | Set adjust: deload day, logged 65 x 3, prescribedReps 4 | DOWN (unchanged maths). |
| 11 | Set adjust: normal day, logged 80 x 5, repMin 6, prescribedReps 8 | DOWN (unchanged). |
| 12 | Bodyweight push-up, A 0 kg x 15, B (deload) 0 kg x 12, Green | reps rule from A, not B. |
Plus: `isDeloadSession` truth table (RED+2 -> true, RED+1 -> false, YELLOW+2 -> false, no row -> false).

## 4. End-to-end test
androidTest via `scripts\fresh-test.ps1`: seed session A and deload session B with readiness rows, open the Workout on a Green day: the card
does not say "Adjusted to the", the weight field is prefilled from the session-A based result.

## 5. Owner checklist (-> `maestro/post-deload.yaml`)
Demo Off. With the history on AutoFit_Fresh (the last session was a deload), start the routine: no "Adjusted to the ... rep range" title;
tick a deload-day set exactly as prescribed: no "harder than planned" prompt.

## 5b. Screens that show this behaviour
Workout (callout, prefill, set-adjust prompt), Today and Readiness headlines (beginner hold).

## 5c. Must NOT show
"Adjusted to the" after a deload; "That set was harder than planned" for a set done as prescribed on a deload day; "holding weights" next to a cut.

## 6. Docs
CLAUDE.md §4 deload bullet: add "The session after a deload uses the last non-deload session as its reference (23 Nov)." `docs/training-principles.md`
(why: a deload is planned recovery, not a performance drop). `docs/report/design-changes.md` new DC entry. `docs/defects.md` row (found by the
UI/UX review, fixed here).

## 7. Report impact
Ch 4 Algorithm (deload block, reference selection); Ch 5 defect found by heuristic review and fixed with tests.
