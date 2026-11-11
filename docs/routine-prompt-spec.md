# Spec: routine-prompt (principle-based prompt, structured outputs, structure checks)

Save as `docs/routine-prompt-spec.md`. Run with `/implement-spec docs/routine-prompt-spec.md`.
Report to `docs/reports/routine-prompt-report.md`. Run order: after profile-v2 is committed. **Cardio:** if `cardio-spec` has NOT run, leave out everything about cardio below (`allowedCardio`, `kind`, `minutes`, `effort`, cardio checks and reminders) and keep the schema strength-only; if cardio runs later, it extends this prompt and schema.
Inputs: `docs/training-principles.md` (v0.3) and `docs/reports/current-routine-prompt.md` (the audit of today's prompt).

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md` (rules 1, 3, 4 and the new 9). Do NOT change the model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`. No test calls the network.
- `domain/` pure Kotlin; all numbers from the principles go into `AutoFitConstants.kt` (one constant per number) and the prompt text is BUILT from those constants, so the prompt and the local checks can never disagree.
- No schema change. No new dependencies.
- The existing name guardrail (master list + allowed list, fail-closed) stays exactly as it is, as the second layer.
- Never weaken or delete existing tests.
- Plan first: the request body builder in `ClaudeAiClient`, how the swap call shares it (do not change the swap call's behaviour), and the response DTOs.

## 1. Prompt file
- New `data/ai/prompt/RoutinePrompt.kt`: `const val ROUTINE_PROMPT_VERSION = 2`, pure `buildRoutineSystemPrompt(): String` and `buildRoutineUserMessage(payload): String`. Remove the old inline `ROUTINE_GENERATION_SYSTEM_PROMPT`.
- System prompt sections, in this order, written as clear instructions (not copied tables verbatim; numbers via constants):
  1. Role (principles 0): structure only, never weights; recent workouts are for continuity of exercise choice only.
  2. Adherence first (philosophy).
  3. Experience levels with their descriptions and what each means for the routine (0a); age and gender as context (no medical claims; for age >= 60 prefer stable variations and the lower volume bound).
  4. Daily activity effects (0b); `null` = treat as SEDENTARY.
  5. Days and split table (1); "the number of days MUST equal daysPerWeek".
  6. Day composition, sets, weekly volume, rep ranges and RIR, exercise selection, core, cardio (2-6b).
  7. Output rules: names only from `allowedExercises` (strength) / `allowedCardio` (cardio), routineName <= 40 chars.
  8. One short EXAMPLE routine for a DIFFERENT profile than typical (e.g. CONSISTENT, STRENGTH, 3 days, full gym), marked "Example only: never copy its names unless they are in your allowed lists."
- Report the system prompt's character and approximate token count; record `ROUTINE_PROMPT_VERSION` with each generated routine in the report's example (not in the database).

## 2. User message (payload)
Extend the JSON payload (keep token pruning, CLAUDE.md rule 1):
`profile`: `experienceLevel` (new enum) + `experienceDescription`, `goal`, `daysPerWeek`, `trainingLocation` (GYM/HOME, now sent), `dailyActivity` (nullable), `age`, `gender`, `equipmentAccess`; `recentWorkouts` (unchanged, last two completed, compressed, strength only); `allowedExercises` (strength, equipment-filtered, non-custom); `allowedCardio` (cardio, equipment-filtered, non-custom).

## 3. Structured outputs
- Use the Claude API structured outputs (`output_config.format` with `type: "json_schema"`, no beta header; see https://platform.claude.com/docs/en/build-with-claude/structured-outputs). Verify the request shape against that page in the plan.
- Schema: `routineName` string; `days` array of `{dayName, exercises: [...]}`; each exercise `{kind: enum STRENGTH|CARDIO, exerciseName: enum <allowedExercises + allowedCardio>, sets, repRangeLow, repRangeHigh, targetRir, minutes, effort}` with all fields required and `additionalProperties: false` (cardio items send sets/reps/RIR as 0, strength items send minutes 0 and effort "NONE"; document this convention in the prompt). Respect the documented limits (no min/max keywords, enum of strings, optional-parameter and anyOf limits).
- The enum is built per request from the payload's allowed lists. If the API rejects the schema as too complex (HTTP 400 "Schema is too complex"), retry ONCE without the name enum (plain string) and rely on the guardrail; log the fallback (no key, no headers) and expose it in the report.
- Capitalisation of enum values is not guaranteed (documented), so the existing case-insensitive canonicalisation stays.
- `stop_reason` `refusal` or `max_tokens` -> `INVALID_RESPONSE` (existing behaviour for max_tokens; add refusal).
- Response DTOs updated for `kind`, `minutes`, `effort`; mapper converts the 0 / NONE convention back to the domain model.

## 4. Local structure checks (new `ValidateRoutineStructureUseCase`, pure)
Hard rules [H] from the principles, fail-closed (the whole routine is rejected): day count = daysPerWeek; unique non-blank day names; 3-8 items per day (cardio counts as an item); no duplicate exercise in a day; sets 1-5; 3 <= low <= high <= 30; width 2-6; RIR 0-4 in 0.5 steps; cardio 5-60 min, at most 1 per day, every day has strength work; routineName 1-40 chars.
- New `AiFailureReason.INVALID_ROUTINE_STRUCTURE` (+ update every exhaustive `when` and `AiErrorMessages`: "The AI's routine didn't meet AutoFit's training rules, so it wasn't saved. Try again.").
- **One automatic repair attempt:** on a structure failure, call the AI once more with the same request plus a short user note listing the broken rules (e.g. "Day count was 6, must be 4"). `MAX_GENERATION_ATTEMPTS = 2`. If the second answer also fails, return the failure. Name-guardrail failures are NOT retried (fail-closed, as before).
- Order: parse -> structure checks -> name guardrails (master list, allowed lists) -> success.
- The same structure checks run in the routine editor on Save for custom routines, EXCEPT the day-count rule (custom routines may have any number of days) and with friendly field-level messages.

## 5. Soft targets -> gentle reminders
Pure `routineReminders(routine, profile): List<Reminder>` from the [S] rules that can be checked locally: weekly sets per muscle group (with the PHYSICAL adjustment), sets per day, exercises per day for the experience level, compound-before-isolation order, pulling sets >= pushing sets (Back vs Chest + Shoulders as the proxy), cardio amount for the goal. Shown as a small `AppCard` "A few gentle reminders" on the routine (collapsed by default, max 3 lines) and in the editor. Never blocks anything.

## 6. Tests (JVM)
- Prompt builder: contains every constant-driven number (e.g. the day-count rule, the rep-range width), the experience descriptions, the "never weights" role line, the example warning; snapshot-style test of section order.
- Payload: new fields present; token pruning tests still pass (only 2 completed workouts, no custom names, no RHR/measurements); `allowedCardio` separated.
- Schema builder: enum = allowed lists; all properties required; no unsupported keywords.
- Structure checks: one test per hard rule (pass and fail at the boundary).
- Repair flow with a fake AI client: first answer 6 days -> second answer 4 days -> success (2 calls); both wrong -> `INVALID_ROUTINE_STRUCTURE` (2 calls); hallucinated name -> no retry (1 call).
- Schema-too-complex fallback: first call 400 -> second call without enum.
- Reminders: each soft rule triggers; none when all targets are met.

## 7. Verification and report
Build + unit tests (+ instrumented if touched), real counts, do not commit. Report: the full new system prompt text, one example payload, the schema, token estimates (old vs new prompt; also the size of the pruned recentWorkouts part on its own, for NFR-02), files, test counts.

## 8. Owner emulator checklist
1. Generate for NEW, General fitness, 3 days, Home (dumbbells, no cardio machines), daily activity PHYSICAL: 3 full-body days, short days, 2 sets, 1-2 core exercises on 2 days, minimal easy cardio (outdoor walk), no technical barbell lifts.
2. Generate for CONSISTENT, Hypertrophy, 4 days, Gym: upper/lower × 2, compounds first, reminders card empty or minimal.
3. Generate several times: no invalid routines saved; if one is repaired the report/log shows 2 attempts.
4. Build a custom 2-day routine with 9 exercises on a day -> field message; reminders show for low volume but Save works when only soft targets are missed.
