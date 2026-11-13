# review-fixes spec (fixes from the independent code review)

Source: `docs/reports/code-review-fable.md` (Claude Fable 5.2, commit `2fe0b18`). The design chat verified H1, M2 and M4 in the code.
**No schema change, no new dependency, model strings untouched, `local.properties` and `docs/private/` never read.** CLAUDE.md applies.
Fix ONLY what is listed. Post-freeze items (L2, L4, L9, L12, L13) stay as they are and go into the report as future work.

## 1. H1: no free text in the AI payload (high)
- `CompressedWorkoutDto`: remove `day` and `date`. The prompt uses recent workouts only for exercise continuity; neither field is needed.
  The list order (newest first) stays. Update `RoutinePayloadBuilder` and any prompt text or example that names those two fields.
- Correct the comment at `ImportRepositoryImpl.kt:15-16` (imported workouts DO reach the payload, as exercise summaries only).
- `ROUTINE_PROMPT_VERSION` = 4 only if the prompt TEXT changes; otherwise keep 3 and note "payload v2" in the report.
- Missing test 1: a workout whose `routineDayName` is user text (custom day name and a Strong import name) never appears anywhere in the
  serialized payload JSON; the JSON has no `day` or `date` key. `NfrTokenBudgetTest` still passes (the history gets smaller).

## 2. M2: Yellow "+1 rep" stays inside the rep range
In the weighted path, a Yellow +1 rep never goes above the exercise's `repRangeHigh`: at the top of the range Yellow holds (same weight,
same reps, rationale "Moderate fatigue: weight and reps held at the top of the range."). Put the cap where the rep range is known
(the prescription use case that already has the range), not in the AI path. Missing test 3 (Yellow, RIR met, last reps = range top ->
reps stay at the top; one below the top -> +1).

## 3. M3: beginner barbell snap uses the beginner result
When `prescribeBeginner` produced the result for a barbell exercise, the loadable-weight snap starts from the beginner rule's own target
(based on the top working weight), not from `log.lastWeightKg`. Missing test 4 (previous sets 60, 60, 50 kg at the top of the range,
simplified, barbell -> result above 60; the dumbbell twin gives the same direction).

## 4. M4: "Save it" never files today's readiness against an old workout
`SaveUnfinishedWorkoutUseCase`: save a readiness row only when the workout's last set (or start) is on `today` in the system zone, the same
rule `FinishWorkoutUseCase` applies to backdated finishes. Otherwise only complete the workout. Test: a workout from two days ago saves
no readiness row; one from today saves it as before; demo override still saves nothing.

## 5. M5: finishing is idempotent
`WorkoutViewModel`: a `finishing` flag set before the finish coroutine starts; `onConfirmFinish` / `completeWorkout` return immediately
if `finishing` or `isCompleted`. Test (missing test 5): two finish calls -> one `finishWorkout` call, one readiness save, streak 1 on Red.

## 6. M1 and wording: documents match the code
Adherence revision is NOT built (supervisor decision pending). In `CLAUDE.md` (section 1 (c), section 3 rule 1's adherence sentence,
rule 8) and `docs/training-principles.md` (the adherence lines), mark it "**planned, not built (pending supervisor approval)**" without
deleting the design. `domain/repository/CloudAiRepository.kt` comment: describe the two operations that exist.
Also: CLAUDE.md rule 5 says permission is requested "from the readiness screen": add "or the Today card, on user tap" (I4).
Section 1: add one sentence that the AI's structure (rep range, target RIR, sets) bounds the local maths indirectly and is range-checked
locally (I1). Rule 1: the generation history sends name, top weight, rep range, average RIR and set count per exercise (no day, no date).

## 7. Cheap low findings
- L1: replace `ReadinessFlagDb.valueOf` and `SwapSource.valueOf` in `AutoFitTypeConverters` with exhaustive `when` mappers and a safe
  default (as `TrackingTypeDb` already does). Test: an unknown stored string maps to the default instead of throwing.
- L3: in `AssessReadinessUseCase`, rethrow `CancellationException` from the three broad catches.
- L6: every `"%.1f".format(...)` / `String.format` in `domain/` and `data/mapper/ReadinessMappers.kt` uses `Locale.US`.
- L7: remove "volume at 70%" from the bodyweight deload text (only reps change).
- L8: after validation, store each generated exercise under its canonical library name (the matched master row's name).
- L10 (part): move the AI client timeouts and both `MAX_TOKENS` values to `AutoFitConstants`; make the history limit a constant
  (`AI_HISTORY_WORKOUTS = 2`) instead of a widenable default parameter.
- L11: rewrite the tutorial-style comments in `ClaudeAiClient.kt:37-61` and `:315-318` as short WHY comments; fix the stale comment in
  `AutoFitConstants.kt:374` (8-14 / 12-18) and the v0.4 header (v0.5); tidy the other comments the review lists.
- L14: delete `ExampleUnitTest` and `ExampleInstrumentedTest`.

## 8. Verification and report
`assembleDebug`, `assembleRelease`, `testDebugUnitTest`, `assembleDebugAndroidTest`; instrumented via `adb install -r` + `am instrument`
on emulator-5554 (NEVER a Gradle `connected*` task; emulator-5554 is navigate/read only for any manual check). Report
`docs/reports/review-fixes-report.md` with a table: finding -> change -> test. Add a "Resolution" column to the summary table of
`docs/reports/code-review-fable.md` (Fixed / Documented / Future work) without changing the review text. Do not commit.

## 9. Owner emulator checklist
1. Generate a routine with logcat open: it works as before; input tokens drop slightly (no day names or dates).
2. Demo mode Yellow on an exercise already at the top of its range: reps stay at the top.
3. Finish a workout with a quick double tap on Finish: one workout, readiness streak unchanged by the second tap.
