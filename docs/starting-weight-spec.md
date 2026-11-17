# Spec: starting-weight (a suggested first weight for an exercise never done before)

Run order: **9 of 9** (see `claude/spec-queue-2026-11-17.md`; commit the previous spec first). `/implement-spec docs/starting-weight-spec.md`. Report to `docs/reports/starting-weight-report.md`.
Schema change: **no**. No AI change: the estimate is local maths; the AI still never gives a weight.

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change; `domain/` stays pure Kotlin; nothing in `data/ai/` except a privacy test where named; new numbers only in `AutoFitConstants`.
- Never weaken or delete existing tests; if an existing test asserts behaviour this spec changes, STOP and list it first.
- Never a Gradle `connected*` task; install nothing on an emulator. Never change model strings; never read `local.properties`.
- Plan first: name the real classes and functions you will touch (names here come from a code read on 17 Nov and may be off).
- This spec assumes `progression-fix`, `long-break` and `set-adjust` are committed. If one is missing, skip the lines that mention it and say so in the report.
- Report: files changed, real test counts, anything not verified, choices beyond the spec.

## 1. Why
A first-time exercise shows only "First time: enter a starting weight". A user with history on similar lifts gets no help, and a
new user gets no guidance at all.

## 2. Domain (pure `suggestStartingWeight(target, related, repMin, repMax, targetRir, step): StartingSuggestion?`)
- Related exercises = same `primaryMuscleGroup`, same `equipmentType`, same `isCompound` as the target, each with a best e1RM
  (existing `estimatedOneRepMax`) from completed sessions in the last `STARTING_LOOKBACK_DAYS = 90`. None -> null.
- Base = the **lowest** of those e1RMs (conservative), times `STARTING_ESTIMATE_FACTOR = 0.8f`.
- Weight = base / (1 + (repMin + targetRir) / 30), rounded **down** to the exercise's weight step (barbell: largest loadable not
  above it, never below the bar). Below one step or below the bar -> null.
- Returns the weight, the reps (`repMin`) and the name of the exercise the base came from.
- Never used for bodyweight exercises, cardio, or when the exercise has any history of its own.

## 3. UI (Workout screen, first-time exercises only)
- With a suggestion: the neutral card reads "First time. Suggested start: 30 kg x 8, estimated from your Dumbbell Curl." and a
  **Use** button fills the kg and reps of the not-done sets. Nothing is prefilled without the tap.
- Without one: "First time: pick a weight you could lift for about 14 reps." (number = `repMax + 2`). Simplified mode: same.
- The suggestion is an estimate and is labelled as one; the set-adjust prompt (if built) corrects it after the first set.
- Custom exercise names may appear here (local only); they still never go to the AI.

## 4. Tests
One related lift (e1RM 50, range 8-12, RIR 1.5, step 1.25): 50 x 0.8 = 40 -> 40 / 1.3167 = 30.4 -> **30 kg x 8**; two related
lifts -> the lower one is used; different equipment or muscle group -> null; history older than 90 days -> null; barbell below
the bar -> null; exercise with its own history -> never called; callout text with and without a suggestion.

## 5. Owner emulator checklist (second emulator)
1. With dumbbell curl history, add a dumbbell arm exercise never logged: the suggestion names the curl; **Use** fills the sets.
2. A machine leg exercise with no related history: the "about N reps" sentence shows.
3. Fresh install, first workout: every exercise shows the sentence; no numbers are invented.
