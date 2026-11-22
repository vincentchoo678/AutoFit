# Spec: why-this-weight (every prescription explains itself in plain words, with the numbers behind it)

Queue row: 2. Owner decision: execution plan 21 Nov ("the feature the beta tests"). `/ship-spec docs/why-this-weight-spec.md`.
Report: `docs/reports/why-this-weight-report.md`. Schema change: no. AI change: no. plan-review: no.

## 0. Ground rules
CLAUDE.md applies in full (KMP rules: reason codes and their numbers live in `domain/`, wording lives in `presentation/`).
- **Do not change or remove `OverloadRecommendation.rationale`** or any existing rationale string: 45 existing test assertions use
  them (CLAUDE.md §8). The new reason is an ADDITIONAL field; the screen switches to it. Removing `rationale` is a later cleanup.
- No change to any weight, rep or percentage. If making a branch report its reason would change a number, STOP.
- Names below come from a code read on 22 Nov (commit 8790cf1).

## 1. Why
The engine already attaches a sentence to every prescription, but it is engineer-speak ("Fully recovered. Load increased 3.0%
(intermediate baseline + RIR surplus bonus)."), it never names what made the day Red or Yellow (heart rate? the check-in? a hard
last session?), and it is free text that tests can't check branch by branch. The beta's main question is "did you understand why
the app picked your weights, and did you trust them?". A coach says what changed, why, and what it was based on.

## 2. Rule

### 2.1 Domain: a structured reason on every result
- New `domain/model/PrescriptionReason.kt`: `enum class ReasonCode` and
  `data class PrescriptionReason(val code: ReasonCode, val percent: Float? = null, val days: Int? = null, val repMin: Int? = null,
  val repMax: Int? = null, val targetReps: Int? = null, val rirSurplus: Float? = null, val redStreak: Int? = null,
  val rebasedFromKg: Float? = null, val rebasedFromReps: Int? = null, val modifiers: Set<ReasonModifier> = emptySet())`.
  `enum class ReasonModifier { CALIBRATION_PUSH, LOADABLE_SNAP, DEMO }`.
- `OverloadRecommendation` gains `val reason: PrescriptionReason` (no default in the end state: every constructor call sets it, so a
  missed branch is a compile error, not a silent gap). Set it at the SAME place each rationale string is set today.
- Minimum codes (one per distinct branch; the plan must list every branch found in the code and map it; add codes if the code has
  more branches than this list):
  GREEN_INCREASE, GREEN_REP_STEP (never stalls: +1 rep), GREEN_WEIGHT_STEP (never stalls at the top: one step, reps to repMin),
  OVERSHOOT_HOLD, CALIBRATION_HOLD, YELLOW_ADD_REP, YELLOW_HOLD, YELLOW_HOLD_TOP_OF_RANGE, RED_REDUCE, DELOAD,
  LONG_BREAK_HOLD, LONG_BREAK_REDUCE, REBASED, BEGINNER_LOAD_UP, BEGINNER_ADD_REP, BEGINNER_HOLD_HARD, BEGINNER_HOLD_MISSED,
  BEGINNER_YELLOW_HOLD, BEGINNER_RED_HOLD, BW_GREEN_REPS, BW_YELLOW, BW_RED, BW_DELOAD, BW_TOP_OF_RANGE, BW_LONG_BREAK_HOLD.
- Modifiers: CALIBRATION_PUSH where the calibration bonus was added; LOADABLE_SNAP where the barbell snap moved the weight by more
  than `LOADABLE_NOTE_THRESHOLD_KG`; DEMO when the readiness came from Demo mode.
- Cardio (`prescribeCardio`) and first-time exercises keep their current text (they already explain minutes / starting weight).

### 2.2 Presentation: the words
- New pure-Kotlin `presentation/workout/ReasonText.kt` (JVM-tested like `PrescriptionCallout.kt`):
  `fun reasonText(reason: PrescriptionReason, cause: ReadinessCause, simplified: Boolean, kg: (Float) -> String = ::formatKg): String`
  and `fun basedOnText(...)` for the expanded line (2.3).
- `ReadinessCause` (presentation) is built from the `Assessment` the Workout screen already has: the signal that set today's flag
  (worst signal wins, same order as `EvaluateReadinessUseCase`): RHR (with the % above baseline), CHECK_IN (Fresh / A bit tired /
  Run down), EFFORT (last session vs target), NO_DATA, DEMO.
- Wording rules: one sentence, leads with what changes, then why; no "RIR", "e1RM", "tier", "baseline" or "surplus" in simplified
  mode (and avoid them for everyone in the headline; numbers go in the expanded line); kg via the existing formatter.
- Expected sentences (the facts must match; small wording changes are fine, keep the shape):
  | Code + facts | Text (not simplified) | Text (simplified) |
  |---|---|---|
  | GREEN_INCREASE 3.0 %, surplus 1, cause none | "Up 3%: you're recovered and last time had a rep to spare." | — (beginners don't get this code) |
  | GREEN_INCREASE 2.5 %, surplus 0 | "Up 2.5%: you're recovered and hit your target last time." | — |
  | + CALIBRATION_PUSH | "…Your recent sets were easy, so a slightly bigger step." | — |
  | RED_REDUCE −15 %, cause RHR +8.2 % | "Lighter today (−15%): your resting heart rate is 8% above your normal." | same |
  | RED_REDUCE, cause CHECK_IN run down | "Lighter today (−15%): you said you're run down." | (beginner gets BEGINNER_RED_HOLD instead) |
  | DELOAD, streak 2 | "Recovery session: 2 tough days in a row, so −20% and fewer reps." | same |
  | YELLOW_ADD_REP, cause CHECK_IN tired | "Same weight, one more rep: you're a bit tired, so no weight jump today." | same |
  | YELLOW_HOLD, cause RHR +5 % | "Same weight and reps: your resting heart rate is up 5% and last time was below target." | "…and last time felt hard." |
  | OVERSHOOT_HOLD | "Same weight: last time was harder than planned." | same |
  | LONG_BREAK_HOLD 16 d | "Same as last time: it's been 16 days, easing you back in." | same |
  | LONG_BREAK_REDUCE 35 d | "A bit lighter (−10%): it's been 35 days since you last did this." | same |
  | GREEN_REP_STEP | "Same weight, one more rep: the next weight step would be too big a jump." | same |
  | REBASED 6–10, from 110 × 1 | "Set for 6–10 reps: last time was 110 kg × 1, outside that range." | same |
  | BEGINNER_LOAD_UP 12 → 10 | "Heavier: you hit 12 reps on every set, so the weight goes up and you start at 10." | same |
  | BEGINNER_ADD_REP target 9 | "Same weight, aim for 9 reps: every set reached your minimum." | same |
  | BEGINNER_HOLD_HARD | "Same weight: that felt hard last time." | same |
  | BEGINNER_RED_HOLD | "Same weight and reps: you're not feeling your best today." | same |
  | any + LOADABLE_SNAP | second sentence: "Rounded to 82.5 kg so your plates can make it." (replaces `roundedNote`) | same |
  | any + DEMO | prefix "Demo: " | same |

### 2.3 Workout screen
- The flagged callout's detail line shows `reasonText(...)` instead of `rationale` (title unchanged).
- Tapping the callout expands one more line, `basedOnText`: "Based on: last session 60 kg × 8 (1 rep to spare) · today: resting HR
  +8% (Red)". Simplified mode: "(felt Good)" instead of the rep count and no "RIR". Collapsed by default; state survives rotation.
- TalkBack: the callout reads title + reason; the expand action is labelled "Show what this is based on".
- Today's "Up next" card is NOT changed in this spec (it doesn't compute per-exercise prescriptions; note it for later).

## 3. Expected numbers (JVM tests)
1. For every ReasonCode, one domain test that drives `PrescribeOverloadUseCase` (or `prescribeBeginner` / bodyweight) into that
   branch with the inputs of an existing test for that branch and asserts the code AND that weight/reps/percent are unchanged
   from that existing test's expectation.
2. Coverage test: run `PrescribeOverloadUseCase` over a grid (levels NEW/SOME/RETURNING/CONSISTENT × simplified on/off × Green/
   Yellow/Red/deload streak × days 3/20/35 × weighted/bodyweight/barbell × reference in range/below range) and assert every result
   has a reason, and `reasonText` is non-empty for each.
3. `reasonText` table tests: every row of the 2.2 table.
4. Simplified wording: for every code reachable in simplified mode, `reasonText(..., simplified = true)` contains none of
   "RIR", "e1RM", "tier", "baseline", "surplus".
5. Existing tests: all pass unchanged (rationale untouched).

## 4. End-to-end test (androidTest)
`WhyThisWeightFlowTest`: seed one exercise history (reuse the BeginnerRedHoldFlowTest seeding helpers), Demo scenario Red, open the
workout: the callout shows "Lighter today" and "Demo: "; tap it: "Based on:" appears.

## 5. Owner checklist (→ `maestro/why-this-weight.yaml`)
On AutoFit_Fresh, profile Consistent, with at least one finished session of a machine lift (reuse the beginner-red-hold flow's setup
steps; no clearState, no AI):
1. Settings → Demo mode → Green. Start the workout: the lift's reason starts "Up" and mentions recovery; tap it: "Based on: last
   session …" appears.
2. Demo → Yellow: reason starts "Same weight".
3. Demo → Red: reason starts "Lighter today (−15%)" and names the resting heart rate.
4. Clear demo. Profile → Some experience; answer "Run down" (if not already answered today): reason is "Same weight and reps: you're
   not feeling your best today." and nothing on screen contains "RIR".
5. Profile back to Consistent, demo cleared.

## 6. Docs
`docs/user-guide.md` (one paragraph: "Why this weight?"), `docs/PROJECT_STATE.md`, `docs/report/design-changes.md` DC 30, CLAUDE.md §4
one line: "Every prescription carries a ReasonCode; wording lives in presentation/ReasonText.kt."

## 7. Report impact (for Claude in claude.ai)
Ch 4: 4.4 decision flow text (reason codes), 4.6 UI (callout with reason + "Based on"), Table 4.2 unchanged. Ch 5: new section with
test counts, the Maestro flow and two screenshots (Red reason, expanded "Based on"). Ch 1/3: FR-04 already promises a reason; add
"with the readiness signal that caused it". Beta form questions: understood / trusted (1–5).
