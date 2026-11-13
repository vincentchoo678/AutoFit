# AI routine evaluation: results and interpretation

Run `ai_eval_20261113_0926` (13 Nov 2026), prompt v3, debug build, Pixel 8 emulator, the app's current routine model.
12 fixed profiles (P01-P12, `docs/ai-evaluation-spec.md` section 2) x 3 runs = 36 generations, empty workout history, real API.
Raw data: `ai_eval_20261113_0926.csv`; generated summary: `ai_eval_20261113_0926_summary.md`.

## 1. Headline results

| Measure | Result |
|---|---|
| Generations completed | 36 / 36 |
| Accepted on the first attempt (all hard rules [H], both name guardrails) | **36 / 36 (100 %)** |
| Repair calls needed | **0** (prompt v2 on 12 Nov: 3 of 5 generations) |
| Hallucinated exercise names | 0 |
| Real exercise outside the profile's equipment | 0 |
| Response time per generation (median / p95 / max) | **14.9 s / 19.9 s / 21.8 s** |
| Input tokens per call (mean / max) | 8,995 / 10,205 |
| Output tokens per call (mean / max) | 1,909 / 3,191 |
| Gentle reminders (soft targets [S] missed) per routine | 2.5 on average |

## 2. What drives response time and size
- Time grows with the size of the answer: 2-day profiles took 7-9 s (about 900-1,100 output tokens), the 6-day plan 20-22 s
  (2,850-3,190 output tokens). Input size follows the equipment: 6,582 tokens for bodyweight only, 7,188-7,809 for home setups,
  about 10,200 for a full gym (a longer allowed-exercise list).
- The same profile always sends exactly the same input (deterministic payload), and the three runs of a profile produced very similar
  routines (P02's three runs had identical volume per group). Day count and split always matched `daysPerWeek` and the split table.
- The progress-bar estimate (`GENERATION_EXPECTED_MS` = 20 s to reach 90 %) matches the measured p95 of 19.9 s.

## 3. Why the hard-rule result is 100 % (and how to describe it honestly)
Three layers produce it, and the report should separate them:
1. **Constrained output:** structured outputs enforce the JSON shape, and the exercise-name field is an enum of the allowed list, so an
   invented or out-of-equipment name cannot be generated at all. A 0 % hallucination rate is therefore *by construction*; the local
   name guardrail remains as defence in depth (and is tested with fakes).
2. **Prompt alignment:** rules the schema cannot express (day count, 3-8 items per day, rep-range width 2-6) were met first time in
   36 / 36 after prompt v3 aligned the soft rep ranges with the hard width rule (v2 needed repairs in 3 of 5).
3. **Local checks:** `validateRoutineStructure` still checked every answer; it never had to reject one in this run.

## 4. Soft targets: where the routines fall short (and where the measuring tool does)

| Reminder | Routines | Interpretation |
|---|---|---|
| PULL_VS_PUSH | 24 / 36 | **Partly a measurement artefact.** The check compares Back sets with Chest + Shoulders sets. All Shoulders work counts as "push", including rear-delt and face-pull work, which is pulling. Example P03 run 1: Back 9 vs Chest 6 + Shoulders 5 = 11, flagged although back work exceeds chest work. |
| LOW_VOLUME | 17 / 36 | Mostly Arms = 0 or Shoulders = 0-2 in beginner and 2-day profiles (P01, P02, P12): consistent with the prompt's "adherence first, lower end for beginners", but below the table's lower bound for that group. |
| HIGH_VOLUME | 15 / 36 | Mostly Legs (21-34 weekly sets). Legs is one broad group (quads + hamstrings + glutes) measured against a single-muscle range, so a balanced lower-body day exceeds it. Also a known limitation of the broad groups. |
| COMPOUND_ORDER | 7 / 36 | P06, P07, P09, P11: an isolation item before a compound on some day. |
| EXERCISES_PER_DAY / SETS_PER_DAY | 13 / 7 | Days at 7-8 items for beginner profiles, or above the per-day set target. |
| CARDIO_AMOUNT | 13 / 36 | General-fitness profiles with fewer than the 2 suggested cardio items. |

**Conclusion for the report:** the AI met every rule the app enforces, every time. Soft targets were met less consistently (2.5
reminders per routine on average), which is the intended division: hard rules are guaranteed locally, soft targets only advise the user.
Part of the soft-target gap is the reminder logic itself: the pull/push proxy and the broad Legs group over-report. This is a
finding about the evaluation instrument, not only about the model.

## 5. Recommendations (after the code freeze, as future work)
1. Tag each library exercise with a movement pattern (push / pull / legs / core) and use it for the pull-vs-push check instead of the
   muscle-group proxy.
2. Split Legs (and Arms) into finer groups for volume checks, or use per-group ranges that reflect several muscles.
3. Re-run this evaluation after any prompt or model change (the runner makes that a one-tap check), and compare models with the same
   36 generations if the model choice needs justifying.

## 6. Cost
Not computed here: the summary deliberately contains no prices. Take the spend difference from the Claude Console for this run (36 calls,
about 324,000 input and 69,000 output tokens) and add it as "cost per routine" = spend / 36.
