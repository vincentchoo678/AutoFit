# AutoFit design changes since the proposal

Written 13 Nov 2026 against commit `a3e651a`. "Proposal" is `docs/proposal/Form 2_Proposal (v2025-11).docx`; "portfolio" is the
FYP1 portfolio `docs/proposal/_ProjectIPortfolio_Programme_VincentChoo.docx` (scope, FR / NFR, Algorithms 1 to 3, section 4.7).
Code paths are relative to `app/src/main/java/com/autofit/` unless they start with `app/` or `docs/`. Row ids such as A21 or FR-04
refer to `docs/report/traceability.md`.

The FYP handbook rule quoted in `docs/fyp-alignment.md` section 2 is that major changes after approval need the supervisor's prior
approval. The last line of each section says whether that applies. No approval is recorded anywhere in the repository yet (there
is no `docs/meetings.md`), so every "yes" below is still open.

## Summary

| # | Change | Supervisor approval |
|---|---|---|
| 1 | Cardio added (scope) | **Yes** (conflicts with the out-of-scope list) |
| 2 | Four experience levels; daily activity replaces "occupation" | Tell the supervisor |
| 3 | Readiness numbers: -15 % / deload -20 % and reps x0.7; sets never increased | Tell the supervisor |
| 4 | Structured outputs, local structure checks, one repair call | No (stricter than proposed) |
| 5 | Beginner mode without RIR | Tell the supervisor |
| 6 | Weekly adherence review (third AI job) | **Yes**, not built until approved |
| 7 | Testing: automated tests, evaluation and audits in place of UAT | **Yes** (question 6 on the checklist) |
| 8 | Schedule and working method | **Yes** (updated timeline) |
| 9 | RHR deviation in percent; no data means Yellow, not Green | Tell the supervisor |
| 10 | Yellow adds a rep; readiness assessed automatically | Tell the supervisor |
| 11 | Swap: the phone builds the candidates, the AI picks one | No |
| 12 | Rounding: 1.25 kg, barbells to loadable weights | No |
| 13 | Security design: API key and local storage | **Yes** (departs from portfolio 4.7) |
| 14 | NFR-02 token budget reframed | **Yes** |
| 15 | NFR-05 API level corrected | No (text correction) |
| 16 | No free text in any AI payload | No |
| 17 | Supporting features outside the listed functions | Tell the supervisor |

---

## 1. Cardio (scope)

- **Proposal said:** strength training only. The title is "A Hybrid Math-AI Mobile Application for Strength Training". The portfolio's
  out-of-scope list says the app "focuses exclusively on resistance training, progressive overload and biometric recovery tracking".
- **Built:** cardio exercises are a separate kind in the library (22 of the 206 seeded). A cardio item is logged as duration, optional
  distance and effort. The AI may plan at most one cardio item per day (minutes and effort only). Local rules: +10 % time after an
  easy or moderate completion, shorter on Red days. Cardio is excluded from volume, personal records, estimated 1RM and the RIR signal.
- **Why:** the "minimum effective cardio" principle and owner decision 7: "Cardio added to the app on 11 Nov (scope change to report to
  the supervisor)" (`docs/training-principles.md` sections 6b and 8). The proposal's own SDG paragraph cites "strength training and
  cardiovascular exercise".
- **Evidence:** `domain/overload/CardioOverload.kt:36`; `domain/common/AutoFitConstants.kt:230-244`; hard rules in
  `domain/routine/RoutineEditing.kt:154`; tests `CardioOverloadTest`, `CardioExclusionTest`, `CardioRoutineTest`,
  `RoutinePayloadCardioTest`; `docs/reports/cardio-report.md`; migration 8 -> 9 (`data/local/AppDatabase.kt:158`).
- **Supervisor approval:** **yes.** `docs/fyp-alignment.md` section 2 marks it "Conflicts"; `docs/supervisor-meeting-checklist.md`
  question E2 asks to approve it as a scope extension or to hide it as future work.

## 2. Experience levels and daily activity (replacing "occupation")

- **Proposal said:** the profile is "fitness level, age, occupation, gender, goals". Portfolio Algorithm 3 has three levels:
  Beginner +5.0 %, Intermediate +2.5 %, Advanced +1.0 %.
- **Built:** four self-described levels, NEW / SOME / RETURNING / CONSISTENT, each shown with a one-line description. The first three
  use the beginner rates and CONSISTENT uses the intermediate rates. There is no Advanced level. "Occupation" is a three-value enum,
  `dailyActivity` (SEDENTARY / ON_FEET / PHYSICAL). Gym or Home with an equipment list is also collected.
- **Why:** levels: a description is easier to answer honestly than a label, and "Advanced" is outside the target market of beginner to
  intermediate (`docs/fyp-alignment.md` section 3 item 3; `docs/training-principles.md` section 0a). The two tiers keep the old numbers
  for existing users (`domain/model/OverloadModels.kt:13-21`). Daily activity: what matters for a routine is how much recovery the job
  uses, and an enum sends "no free text, no job title" to the AI (`docs/training-principles.md` section 0b).
- **Evidence:** `domain/model/OverloadModels.kt:7-25`; `domain/model/ProfileFields.kt:6`; `data/ai/RoutinePayloadBuilder.kt:70-81`;
  tests `ProfileV2Test`, `ProfileViewModelTest`, `RoutinePayloadProfileTest`; migration 10 -> 11 (`data/local/AppDatabase.kt:209`,
  `MigrationTest.migrate10To11_beginnerBecomesSome_andTheNewProfileColumnsAreNull`); `docs/reports/profile-v2-report.md`.
- **Supervisor approval:** tell the supervisor. It refines FR-01 and removes nothing the requirement asks for.

## 3. Readiness numbers

- **Proposal said:** "reduce load by 10 % to 20 % or enforce a deload routine", and progression by "weight changes (2.5 % - 5 %) or
  increasing the reps/sets". Portfolio scope: "-10 % to -20 % for 'Red' flagged days". Portfolio FR-04: "-15 % to -20 % for
  Red/Deload". Portfolio Algorithm 3: -15 % for one Red, -20 % when the red streak is 2 or more.
- **Built:**

  | Flag | Proposal | Built |
  |---|---|---|
  | Green | +2.5 % to +5 % | +2.5 % to +5 %: beginner tier base 5.0 %; intermediate tier base 2.5 % plus 0.5 % per RIR of surplus, surplus capped at 3, so 4.0 % at most |
  | Yellow | not stated (portfolio: 0 %) | weight held; +1 rep if the RIR target was met and the rep range has room; otherwise hold |
  | Red, one flag | -10 % to -20 % | -15 % load, reps unchanged |
  | Red, 2 or more in a row | "a deload routine" | deload: -20 % load and reps x0.7 on the same routine |
  | Sets | "increasing the reps/sets" | never changed by the maths |

  Bodyweight exercises with no added load use reps as the load: Red reps x0.85, deload reps x0.80.
- **Why:** two fixed steps are explainable and testable, and they follow the portfolio's own Algorithm 3 and FR-04; the proposal's
  10 % lower bound was never used after the portfolio. A deload is a lighter version of the same routine, so no second routine has to
  be generated and it works offline. Sets are part of the routine structure, which the AI designs and the user edits; a change in
  volume belongs to the routine, not to the per-session maths (`CLAUDE.md` section 1). All of these are listed as documented
  decisions in `CLAUDE.md` section 4.
- **Evidence:** `domain/common/AutoFitConstants.kt:35-38,55-64,74-77`; `domain/overload/CalculateProgressiveOverloadUseCase.kt:41-120`;
  `domain/model/OverloadModels.kt:69-81` (a recommendation has a weight and reps, no set count); tests
  `CalculateProgressiveOverloadUseCaseTest` (10), `BodyweightOverloadTest`, `ReviewFixesOverloadTest`.
- **Supervisor approval:** tell the supervisor. The values sit inside the proposal's 10 % to 20 % band and equal the portfolio's.
  The report should use the built numbers and say that sets are not auto-increased.

## 4. Structured outputs, local structure checks and one repair call

- **Proposal said:** the AI "creates workout routine" from the profile. Portfolio FR-07: names are validated against the master list.
  Portfolio 4.7: responses are "under strict regex and schema validation".
- **Built:** five layers on a generation.
  1. The request carries a JSON schema (`output_config.format`) with the allowed exercise names as an enum.
  2. The answer must decode into the DTOs or it is `INVALID_RESPONSE`; a refusal or a cut-off answer is never parsed.
  3. Hard structure rules are checked locally (day count, 3 to 8 items per day, sets 1 to 5, reps 3 to 30, range width 2 to 6, RIR 0 to 4
     in 0.5 steps, cardio limits, name length).
  4. Every name must be in `master_exercises`, and in the list allowed by the user's equipment.
  5. A structure failure gets **one** repair call with a note naming the broken rules. A bad name, a network error or an unreadable
     answer is never retried. Any failure rejects the whole routine and saves nothing.
- **Why:** on 12 Nov prompt v2 needed a repair in 3 of 5 generations because its suggested rep ranges broke the width rule; with
  thinking on, one call spent its whole token budget and returned no JSON. Prompt v3 and the schema fixed both
  (`docs/PROJECT_STATE.md` section 7 and section 8 item 7). The width rule exists "so the on-phone progression (add a rep, then add
  load) has room to work" (`docs/training-principles.md` section 5).
- **Evidence:** `data/ai/prompt/RoutineSchema.kt:25`; `data/ai/ClaudeAiClient.kt:122-124` (thinking off, schema attached), `:165-176`,
  `:187-191`; `domain/routine/RoutineStructure.kt:16`; `data/repository/CloudAiRepositoryImpl.kt:67-76` (repair loop), `:110-154`;
  `domain/common/AutoFitConstants.kt:289`; tests `CloudAiRepositoryRepairTest`, `RoutineSchemaTest`, `RoutineStructureTest`,
  `ClaudeAiClientTest`; `docs/reports/ai-evaluation-results.md`: 36 of 36 accepted on the first attempt, 0 repairs, 0 hallucinated names.
- **Supervisor approval:** no. It implements FR-07 more strictly. A repair call costs a second request; that belongs in the cost
  discussion. Soft targets only produce "gentle reminders" and never reject (`domain/routine/RoutineReminders.kt:66`).

## 5. Beginner mode without RIR

- **Proposal said:** progression "evaluates the Reps in Reserve (RiR) logged by the user". Every user logs RIR.
- **Built:** NEW and SOME users never see or enter RIR unless they switch on "Show RIR (advanced)". They progress by rep completion:
  every set at the top of the range gives +5 % load and reps back to the bottom; otherwise +1 rep or hold. An optional tap, Easy /
  Good / Hard, is stored as estimated RIR 3 / 2 / 0 with `rirSource = EFFORT_TAP`. A Yellow that comes only from "no data" does not
  freeze their progress; a Yellow from a real signal holds; Red and deload use the normal rules. RETURNING and CONSISTENT are unchanged.
- **Why:** "beginners progress by completing reps, which needs no self-rating skill" (`domain/overload/BeginnerProgression.kt:19-21`);
  owner decision of 11 Nov (`docs/training-principles.md` section 0a and section 8 item 9). Routines still carry a target RIR so the
  readiness signal keeps working.
- **Evidence:** `domain/overload/BeginnerProgression.kt:33-82`; `domain/model/Effort.kt:10-21`;
  `domain/common/AutoFitConstants.kt:42-48`; migration 11 -> 12 adds `rirSource` (`data/local/AppDatabase.kt:222`); tests
  `BeginnerProgressionTest` (28), `WorkoutEffortViewModelTest`, `BeginnerEffortMappersTest`; `docs/reports/beginner-effort-report.md`.
- **Supervisor approval:** tell the supervisor. FR-03 still holds (the flag uses RHR and an RIR value), but for these users the RIR is
  an estimate from a tap. The report should say so.

## 6. Weekly adherence review (pending approval, not built)

- **Proposal said:** nothing. The proposal has two AI jobs: routine generation and substitution.
- **Built:** nothing. `domain/repository/CloudAiRepository.kt:8-10` states that two cloud operations exist and that adherence revision
  is planned. No call site exists (`docs/reports/code-review-fable.md` finding M1).
- **Designed:** the phone measures 7-day adherence, decides whether a revision is needed and sets the limits; the AI may only propose an
  easier version of the current routine's structure (remove exercises, fewer sets, at most one day fewer); a local diff guardrail
  rejects anything else; the user must tap "Use new" (`docs/adherence-review-spec.md`, `CLAUDE.md` rule 8).
- **Why it waits:** it is new AI behaviour beyond the approved scope (`docs/fyp-alignment.md` section 2). `docs/PROJECT_STATE.md`
  section 0: build it only after approval, and drop it to future work if approval comes later than about 17 Nov (code freeze 21 Nov).
- **Evidence:** `CLAUDE.md` section 1 (c) and rules 1 and 8 are marked "planned, not built (pending supervisor approval)";
  `docs/reports/review-fixes-report.md` (M1).
- **Supervisor approval:** **yes**, before any code (checklist question E3).

## 7. Testing approach

- **Proposal said:** "Conducting user acceptance testing (UAT) to confirm the math calculation match intended progressive overloading
  parameters (2 % - 5 %) and ensuring offline workout caching works as intended." Portfolio Sprint 5: "User Acceptance Testing, and
  offline fallback testing."
- **Built:**

  | Layer | What | Evidence |
  |---|---|---|
  | JVM unit tests | 1,156, 0 failures: maths, readiness, guardrails, payloads, parsers, ViewModels with fakes | `docs/reports/review-fixes-report.md` section 2 |
  | Instrumented tests | 116 OK at the final audit (115 test methods in the source now): 12 migrations, DAO rules, import rules, UI smoke, timing | `docs/reports/final-audit-report.md` |
  | NFR measurements | maths timing, token counts, offline script, database timings | `docs/reports/nfr-evidence.md`, `perf-results.md` |
  | AI evaluation | 12 fixed profiles x 3 runs through the real pipeline | `docs/reports/ai-evaluation-results.md` |
  | Audits | source and release-APK security audit; independent code review and its fixes | `docs/reports/security-audit.md`, `code-review-fable.md`, `review-fixes-report.md` |
  | Manual system tests | compatibility, robustness, accessibility, release, regression | `docs/test-plan.md` (written; no results recorded yet) |

  No UAT with real users has been done.
- **Why:** UAT with TAR UMT students or a questionnaire needs Faculty Ethics Committee approval first; without it the instruction is to
  "do UAT-style scenario testing yourself and call it that" (`docs/fyp-alignment.md` section 5). Arithmetic is also better proved by
  boundary tests than by a user's opinion: the 2.5 % and 5 % edges and the 4.0 % cap each have a test.
- **Evidence:** the files in the table. The proposal's "2 % - 5 %" in this sentence disagrees with its own "2.5 % - 5 %"; the build
  uses 2.5 (`domain/common/AutoFitConstants.kt:35`).
- **Supervisor approval:** **yes.** Checklist question E6 asks whether scenario testing by the student is enough.

## 8. Schedule and working method

- **Proposal said:** Agile with 2 to 3 week sprints. FYP2: Phase 6 core setup 31 Aug, Phase 7 local logic 14 Sep, Phase 8 cloud AI
  28 Sep, Phase 9 testing 12 Oct, Phase 10 final submission and viva 26 Oct 2026.
- **Actual:** the git history starts on 2 Nov 2026 and holds 65 commits up to 13 Nov (2, 3, 4, 11, 12 and 13 Nov). Planned code
  freeze 21 Nov; FYP Project II deadline about 9 Dec 2026 (`docs/PROJECT_STATE.md` section 0). Work was done as short feature
  iterations, each with a written spec, an implementation report and an owner check on the emulator
  (`docs/PROJECT_STATE.md` section 2), not as five fixed sprints.
- **Why:** not recorded in the repository. The app code from cardio to routine-prompt was committed in one commit on 12 Nov
  (`d075bab`), so the specs and reports, not the commits, show the order of that work (`docs/PROJECT_STATE.md` section 2). Any work
  before 2 Nov and the reason for the later start are **unverified**; the real faculty deadlines must be taken from Google Classroom
  (`docs/supervisor-meeting-checklist.md` section D).
- **Evidence:** `git log`; `docs/PROJECT_STATE.md`; `docs/fyp-alignment.md` section 3 item 9.
- **Supervisor approval:** **yes**: show the updated timeline (it is marked under Progress Review, planning).

## 9. RHR threshold in percent, and no data means Yellow

- **Proposal said:** RHR is compared "against a rolling 7 day baseline to detect changes". Portfolio Algorithm 1: an absolute delta
  (up to 3 bpm Green, up to 7 bpm Yellow, above that Red), and when there is no wearable data it returns Green.
- **Built:** deviation in percent of the baseline: up to 3 % fresh, up to 7 % moderate, above 7 % fatigued. With no RHR the flag comes
  from RIR alone. With neither signal the flag is Yellow ("Not enough data yet"). An RIR signal older than 7 days is ignored.
- **Why:** a percentage "scales with different baselines", and "no evidence must never increase load (safety)"
  (`docs/fyp-alignment.md` section 3 items 1 and 2; `CLAUDE.md` rule 6).
- **Evidence:** `domain/common/AutoFitConstants.kt:15-32`; `domain/workout/SessionSummary.kt:76-78`;
  `domain/readiness/EvaluateReadinessUseCase.kt:46`; `domain/readiness/AssessReadinessUseCase.kt:99,113`; tests
  `ClassifyRhrDeviationTest`, `AssessReadinessUseCaseTest.noSignals_isYellowNotEnoughData`, `lastWorkoutEightDaysOld_rirIsAbsent`.
- **Supervisor approval:** tell the supervisor; update Algorithm 1 in the report. The fusion rule itself (Algorithm 2, worst signal
  wins) is built as designed (`EvaluateReadinessUseCase.kt:49`).

## 10. Yellow adds a rep; readiness is automatic

- **Proposal said:** readiness comes from RHR and the RIR "logged by the user". Portfolio FR-04 and Algorithm 3: Yellow is 0 %.
- **Built:** Yellow never changes the weight. If the last session met its RIR target and the rep range has room, the target is one
  more rep; at the top of the range it holds. Readiness needs no manual entry: it is computed from Health Connect and the last
  session's sets each time, and saved once, when a workout is finished. The red streak therefore counts consecutive red sessions,
  not app openings or calendar days.
- **Why:** Yellow: a small volume step when effort was on target; the cap was added after the code review found the rep target could
  leave the routine's range (`docs/reports/code-review-fable.md` M2). Automatic assessment: opening the readiness screen three times
  on a red day must not create a deload (`domain/workout/FinishWorkoutUseCase.kt:10-16`).
- **Evidence:** `domain/overload/CalculateProgressiveOverloadUseCase.kt:70-89`; `domain/overload/BodyweightOverload.kt:174-186`;
  `domain/workout/FinishWorkoutUseCase.kt:18-41`; tests `ReviewFixesOverloadTest.yellow_rirMet_atTheTopOfTheRange_holdsRepsAndWeight`,
  `AssessReadinessUseCaseTest.assessing_neverSaves`, `openingReadinessThreeTimesOnARedDay_doesNotCreateADeload`;
  `docs/reports/auto-readiness-report.md`.
- **Supervisor approval:** tell the supervisor. FR-04's "0 % for Yellow" stays true for load. Known limit: two workouts on one day
  share one readiness row (`docs/PROJECT_STATE.md` section 8 item 2).

## 11. Swap: the phone builds the candidates, the AI picks one

- **Proposal said:** the AI is used "to dynamically change/substitute workouts on the go", because substitution "is complicated to
  implement with hard coded if-else logic". Portfolio FR-05: a cloud query with a token-pruned payload.
- **Built:** the phone selects the candidates (same muscle group, doable with the user's equipment, not already in the workout,
  ranked). The cache is checked first and re-checked against today's candidates. Only on a miss is the AI asked to choose one name
  from at most 20; the answer must be one of those names. Swaps of cardio or custom exercises are local only. The user can always
  pick from the local list, also offline.
- **Why:** "LOCAL decides what is acceptable; the AI only chooses among these" (`domain/swap/SwapCandidateSelector.kt:9`): the answer
  can then be validated exactly, the request is about 300 tokens, and a stale cache row cannot suggest equipment the user no longer has.
- **Evidence:** `domain/swap/SwapCandidateSelector.kt:17-41`; `domain/swap/SuggestExerciseSwapUseCase.kt:19-50`;
  `data/ai/SwapPrompt.kt:13-22`; `domain/common/AutoFitConstants.kt:458`; tests `SuggestExerciseSwapUseCaseTest`,
  `SwapCandidateSelectorTest`; `docs/reports/swap-fix-report.md`; `docs/reports/nfr-evidence.md` (swap 284 to 308 input tokens).
- **Supervisor approval:** no. It narrows what the AI does. Note for the report: the swap request carries no profile and no history,
  although `CLAUDE.md` rule 1 describes it as "profile metadata + current exercise + candidate names"; the code sends less
  (`data/ai/dto/ExerciseSwapDtos.kt:7-11`).

## 12. Rounding: 1.25 kg and loadable barbell weights

- **Proposal said:** nothing. Portfolio Algorithm 3: "Round to nearest 2.5kg plate increment".
- **Built:** results round to 1.25 kg. For barbell exercises the result is then moved to a weight that can really be loaded with the
  user's bar and plates. A first-time exercise gets no computed weight; the user enters a starting weight.
- **Why:** 2.5 kg steps are too coarse for small loads, and a barbell prescription the user cannot load is useless
  (`docs/fyp-alignment.md` section 3 item 7). An invented starting weight would not be honest (`CLAUDE.md` section 4).
- **Evidence:** `domain/common/AutoFitConstants.kt:159`; `domain/overload/CalculateProgressiveOverloadUseCase.kt:122`;
  `domain/overload/LoadableWeight.kt:44`; `domain/overload/BodyweightOverload.kt:156-162`; tests `LoadableWeightTest` (23);
  `docs/reports/loadable-weights-report.md`.
- **Supervisor approval:** no. Limit: dumbbells and machines keep 1.25 kg rounding (`docs/PROJECT_STATE.md` section 8 item 9).

## 13. Security design: API key and local storage

- **Portfolio said (4.7):** "API tokens and app configurations are encrypted using the Android KeyStore System by using
  EncryptedSharedPreferences"; the endpoint "utilizes TLS 1.3 (HTTPS)"; "Exercise identifiers as well as set counts are the only data
  that is sent to the cloud."
- **Built:**
  - The API key is compiled into the APK through `BuildConfig` and can be extracted from it. No `EncryptedSharedPreferences`.
  - The Room database is not encrypted; it relies on the app sandbox and device encryption. It is excluded from cloud backup.
  - HTTPS only, to one host, with the platform's TLS defaults (no pinning). The negotiated TLS version was not checked.
  - The generation request sends more than identifiers and set counts: profile metadata (level, goal, days, location, equipment, age,
    gender, daily activity) and, per exercise of the last two workouts, name, top weight, rep range, average RIR and set count, plus
    the allowed-name lists.
- **Why:** the key in the APK is an accepted FYP trade-off, since there is no backend to hold it (`CLAUDE.md` section 4;
  `data/ai/ClaudeAiClient.kt:42-43`). Encrypting a key that the app itself must read gives little protection. The profile and history
  summary are what routine design needs; the prompt forbids using the weights to set loads.
- **Evidence:** `app/build.gradle.kts:35`; `docs/reports/security-audit.md` (rows "API key inside the APK", "Room encryption",
  "Backup", "Network"; release re-audit rows 3a and 5); `data/ai/dto/RoutineGenerationDtos.kt:7-54`;
  `app/src/main/res/xml/data_extraction_rules.xml:9-10`.
- **Supervisor approval:** **yes.** Section 4.7 must be rewritten to the real design, with the mitigations (spend limit on the key,
  rotate it after demos, a backend proxy as future work). The biometric boundary in 4.7 holds as written: nothing from Health Connect
  leaves the phone.

## 14. NFR-02: token budget reframed

- **Portfolio said:** payloads keep "API token consumptions below 350 tokens per request".
- **Built and measured:** the pruned history is about 305 tokens for two full workouts. A swap request is 284 to 308 input tokens. A
  routine request is about 7,750 (Home) to 10,397 (Gym) input tokens.
- **Why:** pruning controls only the history part. The request must also carry the equipment-filtered allowed-name list, which the
  fail-closed guardrail and the schema enum need, and the training rules (about 2,500 tokens)
  (`docs/reports/nfr-evidence.md`, "Pruned history vs total request").
- **Evidence:** `docs/reports/nfr-evidence.md` (NFR-02); `NfrTokenBudgetTest`; `domain/common/AutoFitConstants.kt:284`;
  `docs/reports/ai-evaluation-results.md` (mean input 8,995 tokens).
- **Supervisor approval:** **yes.** The proposed wording is in `docs/supervisor-meeting-checklist.md` section B. Note: the 305 figure
  is characters divided by 4, an estimate, not an API count. Prompt caching is not implemented.

## 15. NFR-05: API level

- **Portfolio said:** "Android 8.0 (API level 25) and above, with native Health Connection integration enabled".
- **Built:** `minSdk = 26`. Android 8.0 is API 26. Health Connect needs Android 9 or later, so on Android 8 the app runs with
  effort-only readiness.
- **Why:** a factual correction (`docs/fyp-alignment.md` section 3 item 8). Health Connect is optional by design (`CLAUDE.md` rule 5).
- **Evidence:** `app/build.gradle.kts:27`; `data/healthconnect/HealthConnectManager.kt:42-47,77-81`; `docs/test-plan.md` C01.
- **Supervisor approval:** no. Correct the text. C01 (a real run on API 26) has no result yet.

## 16. No free text in any AI payload

- **Proposal said:** nothing on this. An "Anything to mention?" box was considered during design.
- **Built:** no user-typed text is sent. Custom exercise names are filtered out of the allowed lists and the recent workouts. The day
  name and the date of recent workouts were removed after the code review found that a day name can be user text (finding H1). The
  free-text box was not built.
- **Why:** user text in a prompt is a privacy and prompt-injection risk; the prompt needs recent workouts only for exercise continuity
  (`data/ai/dto/RoutineGenerationDtos.kt:38-39`; `docs/PROJECT_STATE.md` section 8 item 10).
- **Evidence:** `data/ai/RoutinePayloadBuilder.kt:52,57,85,98-99`; tests
  `RoutinePayloadHistoryTest.dayNamesAndDates_neverAppearInTheSerializedPayload`, `customNamesStillNeverAppear`;
  `docs/reports/review-fixes-report.md` (H1).
- **Supervisor approval:** no. Cost: imported custom exercises only partly inform generation (`docs/PROJECT_STATE.md` section 8 item 6).

## 17. Supporting features outside the listed functions

- **Proposal said:** four critical functions.
- **Built in addition:** Strong import, build from history, routine builder, library and folders with drag and drop, edit workout,
  workout flex, resume, warm-ups and plates, rest notification, history and progress charts, dashboard, body measurements, exercise
  library with custom exercises, dark mode, demo mode, evaluation runner (Table B of `traceability.md`).
- **Why:** each has a spec in `docs/` with its reason. `docs/fyp-alignment.md` section 2 classes them as "supporting features inside
  the same scope".
- **Evidence:** Table B, with code, tests and report per feature.
- **Supervisor approval:** tell the supervisor and list them as enhancements. Body measurements are not calorie tracking, which stays
  out of scope.
