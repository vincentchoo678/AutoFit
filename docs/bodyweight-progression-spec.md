# Spec: bodyweight-progression (rep-based overload for bodyweight exercises)

Save as `docs/bodyweight-progression-spec.md`. Run with `/implement-spec docs/bodyweight-progression-spec.md`.
Report to `docs/reports/bodyweight-progression-report.md`. Run order: 1 of 3 (then `navigation-history`, then `dashboard-measurements`).

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Smallest change; do not refactor unrelated files.
- Do NOT change the model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- `domain/` stays pure Kotlin. All new numbers go in `AutoFitConstants.kt`.
- No schema change (database stays at version 5). No new dependencies.
- **The weighted overload path must not change.** Every existing overload test must pass unchanged.
- Never weaken or delete existing tests.
- Plan first: name the existing overload use case/engine, `OverloadRecommendation` and its action types, how an exercise is classified as bodyweight today (the logic behind the "+kg" column), and where the workout pre-fills the kg and reps fields.

## 1. Problem
Bodyweight exercises (push-ups, pull-ups, dips...) go through the weight maths with 0 kg, so their "progression" is always 0 kg. Their real overload variable is reps (and optionally added load).

## 2. Which exercises use this path
Reuse the EXISTING bodyweight classification (the one that shows "+kg"). Do not write a second rule. Rep-based progression applies when the exercise is bodyweight AND the last session's best set had **0 added kg**. If the last session had added load (> 0 kg), use the existing weighted path on the added load, unchanged.

## 3. Rules (pure function in `domain/`, e.g. `prescribeBodyweightReps`)
Inputs: last session's sets for this exercise (reps, RIR), the routine rep range `[repMin, repMax]`, target RIR, today's readiness level, consecutive red count (as the weighted path already receives it).
Let `lastReps` = reps of the best set last session (most reps), `achievedRir` = average RIR of last session's sets, `surplus` = achievedRir - targetRir.

| Readiness | Rule |
|---|---|
| No history | No target: reps field blank, callout "First time: log your reps" (unchanged behaviour). |
| GREEN | `targetReps = lastReps + 1`, or `+2` when `surplus >= BW_BONUS_REP_RIR_SURPLUS` (2.0). Capped at `repMax`. |
| YELLOW | `lastReps + 1` if the RIR target was met (`achievedRir >= targetRir`, same test the weighted Yellow rule uses), else `lastReps`. Capped at `repMax`. |
| RED (one) | `targetReps = max(1, floor(lastReps * BW_RED_REP_FACTOR))`, factor 0.85. |
| Deload (2+ reds) | `targetReps = max(1, floor(lastReps * BW_DELOAD_REP_FACTOR))`, factor 0.80, and the same 70% volume (set-count) rule the weighted deload uses (reuse it, do not copy it). |

**Top of range:** if GREEN or YELLOW and `lastReps >= repMax`, keep `targetReps = repMax` and set `topOfRange = true`. The UI then suggests adding load (section 5). Do not change the reps beyond the range.

Constants to add: `BW_REP_STEP = 1`, `BW_BONUS_REP_RIR_SURPLUS = 2.0`, `BW_RED_REP_FACTOR = 0.85`, `BW_DELOAD_REP_FACTOR = 0.80`, `BW_SUGGESTED_ADDED_LOAD_KG = 2.5`.

## 4. Model
Extend the existing `OverloadRecommendation` minimally, e.g. add `recommendedReps: Int? = null` and `topOfRange: Boolean = false`, plus a way to tell rep-based from weight-based (a new action type, or a `basis` enum `WEIGHT`/`REPS`; pick the one that needs fewer `when` changes and update every exhaustive `when`). Weighted recommendations keep `recommendedReps = null`. Explain in a short comment WHY bodyweight uses reps (overload variable).

## 5. Workout UI (presentation only)
- Rep-based exercises pre-fill the **reps** field of unticked sets with `recommendedReps`; kg ("+kg") stays blank.
- Prescription callout (`PrescriptionCallout.kt`) for rep-based recommendations:
  - GREEN/YELLOW up: "Up <n> rep(s): aim for <target> reps" / second line the existing rationale.
  - Hold: "Same as last time: <target> reps".
  - RED: "Down to <target> reps (-15%)"; deload: "Deload: <target> reps, 70% volume".
  - topOfRange: "Top of your rep range: add <2.5> kg or keep at <repMax> reps".
- Previous column unchanged ("20 reps").
- The summary and readiness screens need no change.

## 6. Tests (JVM)
1. GREEN +1 rep; GREEN +2 with surplus 2.0; capped at repMax.
2. YELLOW met -> +1; YELLOW not met -> hold.
3. RED 20 reps -> 17; RED 1 rep -> 1 (never 0).
4. Deload 20 reps -> 16 and volume reduced exactly as the weighted deload does.
5. lastReps >= repMax on GREEN -> target = repMax, topOfRange true.
6. No history -> no target.
7. Bodyweight exercise whose last best set had +5 kg -> weighted path is used (recommendedReps null).
8. Weighted exercise -> result identical to before (one regression test calling the old path through the new entry point).
9. Callout text builder: each case in section 5.

## 7. Verification and report
`.\gradlew.bat assembleDebug --console=plain`, `.\gradlew.bat testDebugUnitTest --console=plain`; real results with test counts before/after; do not commit. Report: files, model change, constants, any deviation.

## 8. Owner emulator checklist
1. Do a session with push-ups at, e.g., 12 reps RIR 2 (target RIR 2). Next session on Green -> reps pre-filled 13 with "Up 1 rep" callout.
2. Same on Yellow with RIR met -> 13; with RIR missed -> 12.
3. Red -> 10; two reds -> deload reps and fewer sets.
4. Log reps at the top of the range -> "Top of your rep range" callout.
5. A weighted exercise in the same workout behaves exactly as before.
