# Spec: beginner-red-hold (a beginner's Red that comes only from how they feel holds the weight instead of cutting it)

Run order: **next**, after commit 293801e and before `google-signin-spec.md`. Owner decision 21 Nov (`weakness-patch-plan.md` #3: HOLD).
`/implement-spec docs/beginner-red-hold-spec.md`. Report to `docs/reports/beginner-red-hold-report.md`. Schema change: **no**. No AI change.

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change. `domain/` stays pure Kotlin. Nothing in `data/ai/`. Constants and wording live where they live today.
- This changes a documented design decision (CLAUDE.md §4, "Red: one flag = -15% load"). The owner approved it; update §4 as part of this spec (section 5).
- Never weaken or delete existing tests. If an existing test asserts a −15 % or deload result for a **simplified (NEW/SOME, RIR hidden)** weighted exercise
  on a Red that has no Red RHR, STOP and list it first.
- Never a Gradle `connected*` task; install nothing on an emulator. Never change model strings; never read `local.properties`.
- KMP rules (execution plan, Rule 6): no new Android or JVM-only imports in `domain/`. The report states "KMP rules: followed" or lists the exception.
- Plan first. The names below come from a code read on 22 Nov (commit 293801e).

## 1. Why
A beginner's readiness often has no heart-rate data (no wearable). Their Red then comes only from what they told the app: a "Run down" check-in, or an
effort tap of Hard that stores an estimated RIR far under target. Today that cuts every lift by 15 % (and two in a row deload by 20 % with 70 % reps).
For a beginner, a self-reported bad day is a weak signal and the cut is a strong reaction: it erases recent progress and feels like a punishment for being
honest. Holding the weight and reps is the conservative answer: no increase on a bad day, no loss either. A Red that the heart rate confirms keeps the cut.

## 2. Rule

### 2.1 Which Red counts as "self-report only"
New computed property on `Assessment` (`domain/readiness/AssessReadinessUseCase.kt`):

```kotlin
/** Red that no Red heart-rate reading backs up: it rests on the check-in and/or effort only. Demo assessments never count. */
val redFromSelfReportOnly: Boolean get() =
    level == ReadinessLevel.RED && !isDemo &&
        (rhrDeviationPct == null || classifyRhrDeviation(rhrDeviationPct) != ReadinessLevel.RED)
```
- Uses the existing `classifyRhrDeviation` (single source of the RHR thresholds). No new constant: there is no number in this rule.
- RHR missing, not granted, or Green/Yellow with a Red check-in or effort → true. RHR itself Red → false (whatever else is true).
- The saved readiness flag stays **RED** and the red streak still counts it. Only the beginner prescription changes. (If a Red RHR arrives the next day,
  the deload rule sees the streak as it does today.)

### 2.2 Prescription
- `prescribeBeginner` (`domain/overload/BeginnerProgression.kt`) gets a new parameter `holdOnRed: Boolean = false` (default keeps every existing caller
  and test unchanged).
- When `readiness == RED && holdOnRed`: return MAINTAIN at the top weight, reps `minReps.coerceIn(repMin, repMax.coerceAtLeast(repMin))` (the same
  numbers as the existing Yellow-with-real-signal hold), percent 0, rationale **"You're not feeling your best today, so weight and reps stay the same."**
  (it fits both a "Run down" check-in and a Hard effort tap; no "RIR" in it; check that `plainRationale` leaves it as is). The existing guards still run first: no history, top weight 0, or a top set below the
  range still return null (the caller then re-bases as today).
- When `readiness == RED && !holdOnRed`: unchanged (return null → the weighted Red/deload path).
- This applies to **deload too**: a self-report-only Red with a saved streak of 1 or more also holds (it never reaches the deload maths).
- `PrescribeOverloadUseCase.invoke/compute` (`domain/overload/BodyweightOverload.kt`) gets `holdOnRed: Boolean = false` and passes it to
  `prescribeBeginner`. `WorkoutViewModel.resolvePrescription` passes `holdOnRed = simplified && (assessment?.redFromSelfReportOnly ?: false)`.
  `ScenarioPreview` keeps the default (demo Reds are heart-rate Reds).
- **Long-break rule:** it is skipped on Red today because Red has already cut. A held Red has not, so the long-break rule must treat a beginner
  hold like Yellow: 14–27 days → hold (already the result), 28+ days → −10 % from the top weight. Change the `readiness == RED` checks in the
  long-break helper (line ~300) and in `compute` only for this case (`holdOnRed && beginner != null`), nothing else.
- **Untouched:** CONSISTENT and RETURNING users; NEW/SOME with "Show RIR (advanced)" on (not simplified); the bodyweight reps path (Red keeps
  reps × 0.85, deload × 0.80, say so in the report as a known gap); cardio (Red keeps × 0.7); Green and Yellow; the in-workout set adjustment; demo mode.

### 2.3 What the screens say
The Readiness screen and the Today card show the Red rule as a headline (`prescriptionHeadline`, `ReadinessPresentation.kt`). For a beginner hold it
would wrongly say "Reduce load 15%".
- `prescriptionHeadline(level, consecutiveRedFlags, beginnerHold: Boolean = false)`: when `beginnerHold`, return **"Hold load and reps"** (no percent,
  no deload wording). Callers (`ReadinessScreen.kt` ~299, `TodayScreen.kt` ~280 and ~293) pass `simplified && assessment.redFromSelfReportOnly`.
- `ReadinessScreen.kt` ~160: hide the deload volume line ("Volume cut to 70% as well") and `deloadExplanation()` when `beginnerHold`.
- Readiness history rows (`historyEffectText`): pass the same flag, computed from the row's stored RHR deviation and the **current** simplified
  setting, and say **"Loads held (based on how you felt)"**. State in the report that a row from before a change of experience level may be worded
  by today's level (no schema change to store it).
- The flag colour, the word "Fatigued", and the reasons list ("You said: run down") are unchanged.

## 3. Expected numbers (JVM tests)
Machine chest press, range 8–12, step 1.25 kg (default), user SOME, simplified on. Last session 40 × 10, 10, 9, effort Good, 3 days ago unless stated.

| # | Signals today | Mode | Expected (was) |
|---|---|---|---|
| 1 | No RHR, check-in Run down → Red | simplified | MAINTAIN 40 × 9, new rationale (was REDUCE −15 % → 33.75 kg) |
| 2 | RHR +9 % (Red), check-in Fresh | simplified | REDUCE −15 % → 33.75 kg (unchanged) |
| 3 | RHR +5 % (Yellow), check-in Run down → Red | simplified | MAINTAIN 40 × 9 |
| 4 | No RHR, last session tapped Hard (estimated RIR delta < −1) → Red | simplified | MAINTAIN 40 × 9 |
| 5 | Case 1 with saved red streak 1 (would be deload) | simplified | MAINTAIN 40 × 9 (was DELOAD) |
| 6 | Case 1, last session 30 days ago | simplified | REDUCE 36.25 × 9 (long break −10 % from 40) |
| 7 | Case 1, last session 20 days ago | simplified | MAINTAIN 40 × 9 (long-break hold) |
| 8 | Case 1, user CONSISTENT (RIR shown) | not simplified | REDUCE −15 % → 33.75 kg (unchanged) |
| 9 | Case 1, user SOME with "Show RIR (advanced)" on | not simplified | REDUCE −15 % (unchanged) |
| 10 | Case 1, bodyweight push-up 0 kg, last 10 reps | simplified | reps × 0.85 (unchanged, known gap) |
| 11 | Demo Red (RHR 66 vs baseline) | simplified | REDUCE −15 % (unchanged) |
| 12 | No data at all | simplified | Yellow default, unchanged beginner progression |
| 13 | Case 1, top set below range (40 × 6, 6, 5) | simplified | re-base as today (beginner returns null before the hold) |

Plus:
- `Assessment.redFromSelfReportOnly` truth table: Red + RHR null → true; Red + RHR Yellow → true; Red + RHR Red → false; Yellow → false; demo Red → false.
- `prescriptionHeadline` returns "Hold load and reps" for the beginner hold, and the existing strings otherwise (existing tests stay).
- `historyEffectText` returns "Loads held (based on how you felt)" when flagged.
- The new rationale never contains "RIR".

## 4. End-to-end test (instrumented, `scripts\fresh-test.ps1`, AutoFit_Fresh only)
Profile SOME, no Health Connect; one finished session of a machine exercise; answer the check-in "Run down"; open the workout: the card shows
"Same as last time" and the new reason; the weight field is prefilled with the last top weight. Readiness screen headline: "Hold load and reps".

## 5. Docs
- CLAUDE.md §4: after the Red bullet add: "Exception (22 Nov): for beginners in simplified mode, a Red with no Red heart-rate reading (check-in or
  effort only) holds weight and reps instead of cutting, deload included; the flag and streak are saved as Red. The long-break rule applies to that
  hold as on Yellow."
- `docs/training-principles.md`: one paragraph beside the beginner paragraph (why: a self-report is a weaker signal for a novice; the hold is the
  conservative middle).
- `docs/PROJECT_STATE.md` §5 Overload line; `docs/report/design-changes.md` **DC 29** (beginner Red hold, approved 21 Nov, reason, tests).
- Report impact (for Claude's report pass, not this agent): Ch 4 Fig 4.6, Algorithm 4 (beginner block), Table 4.2; Ch 3 FR-04.

## 6. Owner emulator checklist (second emulator, demo cleared)
1. Profile: Some experience, Health Connect skipped. Log one session of a machine lift (e.g. 40 × 10, 10, 9). Finish.
2. Next day (or change the date), answer the check-in "Run down". Today card headline: "Hold load and reps".
3. Start the workout: that lift says "Same as last time", reason "You're not feeling your best today…", 40 kg prefilled.
4. Profile → Consistent: start again: the lift is cut 15 % as before. Switch back.
5. Readiness history: the row says "Loads held (based on how you felt)".
