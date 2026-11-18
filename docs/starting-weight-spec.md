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

## 3b. Fit with specs committed since 17 Nov (added 18 Nov; all in git log up to f9ab2f1)
- **"Related" uses equipment, not the label.** `equipmentType` is only a display string (weight-steps report). Match on the same
  equipment class as `weightStepFor` decides it from `requiredEquipment`: barbell / dumbbells / cable-or-machine / other. Plus the same
  `primaryMuscleGroup` and `isCompound`. Extract a small pure `equipmentClassOf(exercise)` shared with `weightStepFor`; do not copy it.
- **Formula:** `estimatedOneRepMax` is Epley (`w x (1 + reps/30)`, single = weight). Invert that same formula (one shared helper next to
  it), so the suggestion and the e1RM can never disagree. Step = `weightStepFor(exercise, settings)`; barbell rounds DOWN to a loadable
  weight with the user's plates (`loadableWeights`), never below the bar.
- **set-weight-fill:** "Use" writes real kg and reps text into every not-done row (blank rows included), so no grey ghost is involved.
- **prescription-accuracy:** a first-time exercise keeps `prescribedKg/Reps = null`, also after "Use" (it is the user's choice, not a
  prescription; mixing estimates into the accuracy card would blur it). Say so in the report; storing it separately is future work.
- **set-adjust** corrects a bad estimate after the first set (no change needed). Demo mode: unchanged (history-based, changes nothing
  until tapped). Imported Strong sessions count as related history (real data: expect suggestions on Pixel_8 for new exercises).
- **End-to-end test (new pattern from plateau):** add `androidTest/.../StartingWeightFlowTest.kt` (in-memory Room, real repositories,
  real WorkoutScreen, test-only prefs, no AI): seed Dumbbell Curl sessions (best e1RM 50, within 90 days), open a workout with a
  never-logged dumbbell arm exercise, range 8-12, RIR 1.5: card text contains "Suggested start: 30 kg x 8" and "Dumbbell Curl"; tap
  "Use": not-done rows show 30 and 8; logged prescription stays null. Control: a machine leg exercise shows "about 14 reps".
  Build only; put the find-by-name run command in the report.

## 4. Tests
One related lift (e1RM 50, range 8-12, RIR 1.5, step 1.25): 50 x 0.8 = 40 -> 40 / 1.3167 = 30.4 -> **30 kg x 8**; two related
lifts -> the lower one is used; different equipment or muscle group -> null; history older than 90 days -> null; barbell below
the bar -> null; exercise with its own history -> never called; callout text with and without a suggestion.

## 5. Owner emulator checklist (AutoFit_Fresh; look and feel only if the end-to-end test passes)
1. With dumbbell curl history, add a dumbbell arm exercise never logged: the suggestion names the curl; **Use** fills the sets.
2. A machine leg exercise with no related history: the "about N reps" sentence shows.
3. Fresh install, first workout: every exercise shows the sentence; no numbers are invented.
