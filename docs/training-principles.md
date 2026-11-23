# AutoFit training principles (v0.5, owner-approved)

Changelog: v0.5 soft rep ranges fitted inside the hard width rule.

Save as `docs/training-principles.md`. This is the source of truth for (a) the routine-generation system prompt and (b) the local post-generation quality checks. Edit the values here first; the spec copies them into `AutoFitConstants` and the prompt.

Legend: **[H]** = hard rule (a routine breaking it is rejected locally), **[S]** = soft target (the prompt asks for it; local check only warns / is measured in the model evaluation).

## Philosophy: adherence first
Start with the minimum effective routine the user can realistically follow, then let consistency earn more. A routine the user completes beats a "better" routine they skip. Every rule below leans to the lower end for less experienced users; the weekly adherence review (see `adherence-review` spec; **planned, not built (pending supervisor approval)**) only ever makes a routine easier, never harder (a "level up" is future work).

## 0a. Experience level (replaces Beginner / Intermediate)
Shown to the user with these descriptions; the same value + description is sent to the AI.
| Value | Label | Description | Local progression rates | Column used below |
|---|---|---|---|---|
| `NEW` | New to training | I have never trained regularly or been to a gym. | beginner | Beginner, at the LOW end |
| `SOME` | Some experience | I've played sports or tried the gym, but never consistently. | beginner | Beginner |
| `RETURNING` | Returning | I trained consistently before, but not recently. | beginner | Beginner (upper end allowed) |
| `CONSISTENT` | Consistent | I've trained regularly for 6+ months and want better tracking and progression. | intermediate | Intermediate |
- `NEW`: 3-5 exercises per day, 2 sets per exercise, weekly volume at the lower bound of section 4, only stable / machine / dumbbell / bodyweight variations, no technical barbell lifts.
- Days per week for `NEW` / `SOME`: the profile screen suggests "Most people new to training stick with 3-4 days a week" when 5-6 is chosen. It does not block; the routine then keeps each day short (lower end of section 2).
- Existing profiles migrate: Beginner -> `SOME`, Intermediate -> `CONSISTENT`.
- **No RIR for beginners (owner decision 11 Nov):** `NEW` and `SOME` never see or enter RIR. Routines still carry a target RIR internally (default 2) so readiness keeps working, but the user sees only sets and reps, plus an optional one-tap "How did that feel? Easy / Good / Hard" after an exercise. Beginners progress by rep completion (all sets at the top of the range -> +5 % load; otherwise +1 rep or hold). The prompt should still output `targetRir`, but explain nothing about RIR in names or day design for these levels.
- **Beginner Red from self-report only (owner decision 21 Nov):** a beginner's Red that no Red resting heart rate backs up (a "Run down" check-in, or a Hard effort tap) holds weight and reps instead of cutting 15 % or deloading. A self-report is a weaker signal for a novice, and a cut erases recent progress; no increase and no loss is the conservative middle. A Red heart rate keeps the cut.

## 0. Role of the AI (put this first in the prompt)
- The AI designs routine STRUCTURE only: split, day names, exercise selection and order, sets per exercise, rep range, target RIR.
- It never prescribes weights. AutoFit computes all loads, progression, readiness and deloads on the phone, inside the rep range and target RIR the routine sets.
- Recent workouts are context for **exercise selection and continuity only** (what the user has trained recently and can perform). They are not for setting loads or volume progression.
- A second, weekly job (adherence revision, **planned, not built (pending supervisor approval)**) is defined in the `adherence-review` spec: the phone measures adherence and sets limits; the AI only proposes an easier version of the CURRENT routine within those limits.

## 0b. Daily activity (new profile field: `dailyActivity`)
Sent to the AI as one enum value; no free text, no job title.
| Value | Shown to the user as | Effect on the routine |
|---|---|---|
| `SEDENTARY` | Mostly sitting (desk work, studying, driving) | Normal volume. **[S]** Extra upper-back and glute work (at least as many pulling sets as pushing, at least one glute or hip-extension exercise per lower day); easy cardio is welcome. |
| `ON_FEET` | On my feet most of the day (retail, teaching, nursing, hospitality) | Normal volume. **[S]** Avoid very high leg volume (stay in the lower half of the Legs range); calves and long walking cardio are lower priority. |
| `PHYSICAL` | Physically demanding work (construction, warehouse, manual trades, delivery) | **[S]** Recovery budget is partly used at work: total weekly volume at the lower end of section 4 (about 20 % less), compounds at RIR 2-3 (not lower), at most one heavy hip-hinge exercise per week per day type, cardio easy and short (or none). |
- Local quality check uses the adjusted ranges (for `PHYSICAL`, section 4 upper bounds × 0.8) for its warnings.

## 1. Days and split
- **[H]** Number of days = `daysPerWeek` exactly. Day names unique and non-blank.
- **[S]** Train each major muscle group at least twice a week when `daysPerWeek >= 3`.
- Split by days per week:
  | Days | Split | Day names |
  |---|---|---|
  | 2 | Full body A / B | "Full Body A", "Full Body B" |
  | 3 | Full body A / B / C | "Full Body A/B/C" |
  | 4 | Upper / Lower × 2 | "Upper A", "Lower A", "Upper B", "Lower B" |
  | 5 | Upper / Lower + Push / Pull / Legs | "Upper", "Lower", "Push", "Pull", "Legs" |
  | 6 | Push / Pull / Legs × 2 | "Push A", "Pull A", "Legs A", "Push B", "Pull B", "Legs B" |
- A and B days use different exercise variations where the allowed list permits (e.g. a horizontal press on A, an incline or vertical press on B).

## 2. Day composition
- **[H]** 3-8 exercises per day; no exercise twice in the same day.
- **[S]** Beginners 4-6 exercises per day, intermediates 5-7.
- **[S]** Hard sets per day: beginners <= 16, intermediates <= 20 (about 45-75 minutes).
- **[S]** Order: multi-joint compound lifts first, then single-joint isolation, core last.
- **[S]** Each week covers the main movement patterns: horizontal push, horizontal pull, vertical push, vertical pull (when available), squat or lunge, hip hinge, core. Weekly pulling sets >= pushing sets.

## 3. Sets per exercise
- **[H]** 1-5 sets per exercise.
- **[S]** Beginners 2-3 sets, intermediates 3-4. Main compound lifts may get 1 more set than isolation work.

## 4. Weekly volume per muscle group (hard sets)
Local check uses the library's 6 groups (Chest, Back, Shoulders, Arms, Legs, Core); the prompt can speak about finer muscles.
| Goal | Beginner | Intermediate |
|---|---|---|
| Hypertrophy | 8-12 per group (Legs 10-16, Arms 6-12) | 12-18 per group (Legs 14-22, Arms 8-16) |
| Strength | 6-10 per group, most of it on the main lifts | 8-14 per group |
| General fitness | 6-10 per group | 8-12 per group |
- **[S]** These are targets for the prompt and the evaluation. Local check: a gentle reminder (never a rejection) when a group is under half the lower bound or over 1.5× the upper bound; shown on the routine and in the editor.

## 5. Rep ranges and target RIR by goal
- **[H]** `3 <= repRangeLow <= repRangeHigh <= 30`; `targetRir` between 0 and 4 in steps of 0.5.
- **[H]** Rep range width (`high - low`) between 2 and 6, so the on-phone progression (add a rep, then add load) has room to work.
| Goal | Compound lifts | Isolation / accessories | Target RIR (beginner / intermediate) |
|---|---|---|---|
| Hypertrophy | 6-10 or 8-12 | 10-15 or 12-18 | compounds 2-3 / 1-2; isolation 1-2 / 0-2 |
| Strength | main lifts 3-6, other compounds 5-8 | 8-12 | main lifts 2-3 / 1-2; others 2 / 1-2 |
| General fitness | 8-12 | 10-15 | 2-3 / 2 |
- Bodyweight exercises that most users can do for many reps (push-ups, squats, lunges): 8-14 or 12-18; hard variations (pull-ups, pike push-ups, archer push-ups): 5-10 or 6-12.

**On the phone: a last set outside the rep range is re-based (local maths, not the AI).** If the last logged set of a
weighted exercise has reps outside the routine's range (a heavy single, an imported set, a range that changed), the phone
does not repeat it. It takes the set's estimated 1RM (a single counts as the 1RM itself; reps above 15 count as 15),
moves the reps to the nearest end of the range and works out the weight for those reps at the target RIR. Green and
Yellow hold that estimate (no extra load or rep on top of an estimate; barbell weights round down to a loadable weight);
Red and deload apply their usual reductions from it. Example: 110 kg x 1 with a 6-10 range at RIR 1.5 becomes 87.5 kg x 6.
Beginner (rep completion) mode does the same when every set at the top weight was below the range (it starts from that
top-weight set and never shows RIR); a near miss on some sets still holds the weight and works back up. The Workout card
is then titled "Adjusted to the 6-10 rep range". Bodyweight-reps exercises are not affected.

**On the phone: the previous session is judged by its reference set, not its last set (local maths).** A lighter back-off set
or a fatigue drop on the last set must not set the next weight. The phone picks the heaviest working weight (if any set is
inside the rep range, only in-range sets count, so a heavy single followed by in-range work does not win), takes the lower
median of the reps at that weight, and the lowest RIR logged there (unknown RIR counts as on target). Example: 40x10, 40x10,
30x12 with Green gives 41.25 kg x 10, not a step up from 30 kg. The Workout card's "from" weight is the reference weight.

**On the phone: after a long break the first session back does not go up (local maths).** Strength is roughly kept for two to three
weeks and falls after that. If the previous completed session of THIS exercise was 14-27 days ago, Green and Yellow hold last time's
weight and reps (no increase, no extra rep). At 28 days or more they take 10% off the weight (same reps). Red and deload are unchanged
(their cut is already larger; the two are never stacked), and bodyweight rep exercises only hold their reps, never lose them.
Example: 3 x 40 kg x 10 comes back as 40 x 10 after 15 days and about 36.25 x 10 after 30 days. Demo mode skips this rule.

**On the phone: a reference set that was clearly too hard never earns an increase (local maths).** If the reference set's logged RIR was
MORE than 1.0 under the routine's target (for example RIR 0 against a target of 1.5), a Green day holds the same weight and reps instead of
adding load ("Last time was harder than planned: same weight today."). It is the same gap the in-session "lower the remaining sets?" prompt
uses, so the prompt and the next session agree, and it is a conservative design default rather than a cited value. A gap of exactly 1.0 does
not hold, a blank RIR counts as on target, and Yellow, Red, deload, re-based sets, beginner rep-completion and bodyweight rep work are
unchanged (rep-only work has no overshoot brake yet). The long-break rule still runs after it and wins.
Example: 87.5 x 6 at RIR 0, then 82.5 x 6 twice, gives 87.5 x 6 on a Green day (not 90 x 6).

**On the phone: the session after a deload starts from the last normal session (local maths, 23 Nov).** A deload is planned recovery,
not a drop in performance: its lighter sets with 70 % of the reps sit below the rep range on purpose. If they became the reference, the
next session would re-base from them and the deload would compound instead of ending. So a session whose day had a Red flag with a
deload streak (two or more Reds in a row) is skipped when the phone picks the reference session; it uses the most recent non-deload
session of that exercise. A day without a readiness row is not a deload, and if every earlier session was a deload the newest is used
as before. The long-break rule still counts from the most recent session of any kind (the user did train that day), and a second deload
in a row is computed from the pre-deload reference too, never stacked. During a deload, the in-session "lower the remaining sets?" prompt
compares the reps with the prescribed deload reps, not the bottom of the range, so a set done as prescribed is not "harder than planned".
Example: 80 x 8, 8, 7, then a deload at 65 x 4, 4, 4, gives about 82.5 x 8 on the next Green day (not about 59 kg re-estimated from 65 x 4).

**On the phone: Green never prescribes "no progress".** Weights round to 1.25 kg, so on light loads (about 25 kg and under for
the Consistent tier) a +2.5% step can round back to the same weight. When that happens: below the top of the rep range the
phone keeps the weight and adds one rep (20 kg x 10 becomes 20 kg x 11); at the top of the range it adds one 1.25 kg step and
returns reps to the range minimum (20 kg x 12 becomes 21.25 kg x 8). Barbell weights that already move up are unchanged, and
Yellow, Red, deload and re-based results are unchanged.

## 6. Exercise selection
- **[H]** Every name exactly from `allowedExercises` (enforced by structured output + the existing guardrail).
- **[S]** Beginners: prefer stable, easy-to-learn variations (dumbbell, machine, goblet squat, push-up progressions) over technical barbell lifts; at most one technical barbell lift per day.
- **[S]** Strength goal: build days around the main lifts the equipment allows (squat, bench, deadlift or hinge, overhead press, row/pull-up variants).
- **[S]** Continuity: if an exercise in `recentWorkouts` is in `allowedExercises` and fits the new split, prefer keeping it (the user already knows it and AutoFit already has progression data for it).
- **[S]** Home / bodyweight-only users: use unilateral and harder variations to reach enough effort; include a vertical-pull substitute (towel row, doorframe row) when no pull-up bar exists.
- **[S]** No two near-identical exercises on the same day (e.g. two flat dumbbell presses).
- **[S]** Core: 1-2 core exercises on 2 days a week in the first routine (the user can change it later). No separate core day.

## 6b. Cardio blocks (new)
- Cardio exercises are a separate kind in the library (tracking = duration + effort, not sets/reps/kg). Examples: Brisk Walk, Outdoor Run, Treadmill Walk/Run, Stationary Bike, Rowing Machine, Elliptical, Stair Climber, Jump Rope, Bodyweight Intervals. Outdoor walking/running needs no equipment; machines need the matching equipment token (TREADMILL, STATIONARY_BIKE, ROWER, ELLIPTICAL, STAIR_CLIMBER, JUMP_ROPE). Gym = all.
- In a routine a cardio item has `minutes` and `effort` (`EASY` / `MODERATE` / `HARD`) instead of sets, reps and RIR.
- **[H]** 5-60 minutes per item; at most 1 cardio item per day; every day must contain strength work (no cardio-only days).
- **[S]** Minimum effective cardio (the least the user can comply with): general fitness 2 items a week (MODERATE, 20 min); hypertrophy 1 item (EASY, 10-15 min, after lifting); strength 0-1 item (EASY, 10-15 min, never right before heavy lower-body work). No cardio-only days.
- **[S]** HARD effort at most once a week, never on the day before a lower-body day; `PHYSICAL` daily activity: EASY only.
- **[S]** Cardio goes after the strength work on the same day.
- Local behaviour (not the AI's job): time progression after an EASY/MODERATE completion (+10 %, capped), easier/shorter on Red days, weekly minutes on Today vs about 150 moderate minutes; cardio is excluded from volume, PRs, e1RM and the RIR readiness signal.

## 7. Naming
- `routineName`: short and descriptive, e.g. "4-Day Upper/Lower (Home Dumbbells)". Max 40 characters **[H]** (the app's rename limit).

## 8. Owner decisions (resolved 5 Nov)
1. New / some-experience users at 5-6 days: suggest 3-4, do not block.
2. Volume ranges: keep as in section 4.
3. Volume check: a gentle reminder, never a rejection.
4. Core: 1-2 core exercises on 2 days in the first routine; user may change.
5. Keep sending the last two workouts for continuity (generation only).
6. PHYSICAL daily-activity adjustments: agreed.
7. Cardio: the minimum effective amount (section 6b); no cardio-only days. Cardio added to the app on 11 Nov (scope change to report to the supervisor).
9. Beginners (NEW / SOME): no RIR shown or asked; rep-completion progression and an optional effort tap (11 Nov).
8. Weekly adherence review (**planned, not built (pending supervisor approval)**): AI proposes within locally set limits, with a phone-only fallback; easier only; user chooses "Use new" or "Keep current".
