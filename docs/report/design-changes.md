# AutoFit design changes since the proposal

Written 13 Nov 2026 against commit `a3e651a`. "Proposal" is `docs/proposal/Form 2_Proposal (v2025-11).docx`; "portfolio" is the
FYP1 portfolio `docs/proposal/_ProjectIPortfolio_Programme_VincentChoo.docx` (scope, FR / NFR, Algorithms 1 to 3, section 4.7).
Code paths are relative to `app/src/main/java/com/autofit/` unless they start with `app/` or `docs/`. Row ids such as A21 or FR-04
refer to `docs/report/traceability.md`.

The FYP handbook rule quoted in `docs/fyp-alignment.md` section 2 is that major changes after approval need the supervisor's prior
approval. The last line of each section says whether that applies. Approvals are recorded in `docs/meetings.md`. As of 20 Nov 2026
the supervisor has approved 1 (cardio), 23 (check-in) and 24 (calibration) and set a rule for new features (section 28); the other
"yes" rows (6, 7, 8, 13, 14) are still open until confirmed there.

## Summary

| # | Change | Supervisor approval |
|---|---|---|
| 1 | Cardio added (scope) | **Approved** (see `docs/meetings.md`) |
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
| 18 | Reference set and "Green never stalls" (progression maths) | Tell the supervisor |
| 19 | Long break: hold after 14 days, -10 % after 28 | Tell the supervisor |
| 20 | In-session set adjustment (suggest, never automatic) | Tell the supervisor |
| 21 | Overshoot hold: a too-hard last session is not increased | Tell the supervisor |
| 22 | Weight steps per equipment type | No (extends 12) |
| 23 | Daily check-in as a third readiness signal | **Approved** (see `docs/meetings.md`) |
| 24 | Prescription accuracy and Green calibration | **Approved** (see `docs/meetings.md`) |
| 25 | Plateau note | Tell the supervisor |
| 26 | Starting-weight suggestion for first-time exercises | Tell the supervisor |
| 27 | Usability changes from owner testing (17-18 Nov) | No |
| 28 | Exercise guidance: how-to text, muscles worked, read-aloud, owner videos (planned) | Covered by the beginner-friendly rule |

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
- **Supervisor approval:** **approved** (recorded in `docs/meetings.md`). Before approval: `docs/fyp-alignment.md` section 2 marked it "Conflicts"; `docs/supervisor-meeting-checklist.md`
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

---

Sections 18 to 27 were added on 18 Nov 2026 against commit `e5e893e`. They cover the specs run on 17 and 18 Nov. Each was written
in `docs/<name>-spec.md`, implemented by Claude Code (`docs/reports/<name>-report.md`), tested by the owner on the test emulator and
committed separately. Thresholds marked "design default" are conservative values chosen by the developer, not taken from a cited
study; the report must justify each one or cite a source.

## 18. Reference set and "Green never stalls"

- **Proposal said:** Algorithm 1 prescribes from "the last session". The portfolio does not say which set of the session.
- **Built:** the rule works from a reference set: the heaviest weight done inside the rep range, its lower-median reps and the lowest
  RIR, instead of the last logged set (a back-off or fatigue set no longer drives the next session). On a Green day a rounding result
  equal to the old weight (e.g. 20 kg x 1.025 = 20) adds one rep instead, or at the top of the range one weight step with reps back
  to the bottom.
- **Why:** both faults were predicted from the code and reproduced by failing tests before the fix (10 of 16 cases).
- **Evidence:** `domain/overload/ReferenceSet.kt`, `BodyweightOverload.kt`; `ProgressionFixTest`; `docs/reports/progression-fix-report.md`;
  commits `ebdaf6b`, `b5de42b` (two old tests updated with the owner's approval, reasons in the report).
- **Supervisor approval:** tell the supervisor. It is a correction of Algorithm 1's input, not a new rule.

## 19. Long break

- **Proposal said:** nothing on time away from an exercise.
- **Built:** 14-27 days since the exercise was last done: the weight is held; 28 days or more: -10 % (rounded to the step; the card
  shows the real percent). Red and deload are not cut twice; bodyweight reps are only held. Off while a Demo scenario is active.
- **Why:** after a break the last logged performance overstates what the user can do today.
- **Evidence:** `domain/overload/LongBreak.kt`; `LongBreakTest`; `docs/reports/long-break-report.md`; commit `7a0df5c`.
- **Supervisor approval:** tell the supervisor. 14 / 28 days and 10 % are design defaults.

## 20. In-session set adjustment

- **Proposal said:** prescriptions are fixed before the workout.
- **Built:** after a working set the app may suggest lowering the remaining sets by 5 % (reps below the range or RIR more than 1 under
  target) or raising them by 2.5 % (Green only, RIR at least 2 over target). Apply / Dismiss; never automatic; at most 2 steps per
  exercise per workout. Nothing new is stored.
- **Why:** the set just logged is the most direct readiness signal; this is RIR-based autoregulation within the session.
- **Evidence:** `domain/overload/SetAdjustment.kt`; `SetAdjustmentTest`, `WorkoutViewModelTest`; `docs/reports/set-adjust-report.md`;
  commit `e02cb29`.
- **Supervisor approval:** tell the supervisor. Gaps 1.0 / 2.0 RIR and -5 / +2.5 % are design defaults.

## 21. Overshoot hold

- **Proposal said:** Green increases the load.
- **Built:** on a Green day, if the reference set's RIR was more than 1.0 under target, the weight is held ("Last time was harder than
  planned: same weight today."). Found by the set-adjust report: without it, the set the app itself called too hard drove an increase.
- **Evidence:** `BodyweightOverload.kt`; `OvershootHoldTest`; `docs/reports/overshoot-hold-report.md`; commit `d071836` (one old test
  fixture changed with the owner's approval: RIR 0.5, exactly on the boundary).
- **Supervisor approval:** tell the supervisor. Gap 1.0 is a design default, the same value as section 20.

## 22. Weight steps per equipment type

- **Proposal said:** section 12 (1.25 kg rounding, barbells to loadable weights).
- **Built:** Settings for a dumbbell step and a machine/cable step (default 1.25, so behaviour is unchanged until set). All rounding
  uses the exercise's step. Also fixed: a barbell "hold" that the user's plates cannot make now rounds down, not up (88.75 -> 85, not 90).
- **Evidence:** `domain/overload/WeightStep.kt`, `LoadableWeight.kt`; `WeightStepsTest`, `WeightStepForTest`, `LoadableWeightTest`;
  `docs/reports/weight-steps-report.md`; commit `cc801f0`.
- **Supervisor approval:** no. Extends section 12.

## 23. Daily check-in

- **Proposal said:** readiness from resting heart rate and RIR.
- **Built:** an optional one-tap answer, "Fresh / A bit tired / Run down", mapped to Green / Yellow / Red and fused with the other
  signals (worst wins; skipped = no signal). Asked once a day before a workout (Settings switch to stop asking), or answered from the
  Today card or the Readiness screen. Stored with the day's readiness row (Room v14). Never in an AI payload (test).
- **Why:** without a wearable, readiness rests on the last session's effort, which can be days old.
- **Evidence:** `domain/readiness/EvaluateReadinessUseCase.kt`, `CheckInStore.kt`; `CheckInAssessTest`, `CanEditCheckInTodayTest`,
  `RoutinePayloadProfileTest.payload_json_neverContainsTheCheckIn`, `MigrationTest.migrate13To14`; reports `check-in`, `check-in-access`;
  commits `c2a5448`, `e5d920d`. An end-of-workout check-in was considered and rejected (cannot change today's weights; duplicates RIR).
- **Supervisor approval:** **approved** (recorded in `docs/meetings.md`). It adds a self-reported input to the readiness model. The mapping is a design default.

## 24. Prescription accuracy and Green calibration

- **Proposal said:** nothing on measuring the prescriptions.
- **Built:** each working set stores what was prescribed (Room v15). Sets are scored HIT / EASY / MISS; a History card shows the
  30-day split after 20 scored sets; a debug CSV export feeds the evaluation chapter. On Green days only: two sessions of all-easy sets
  give +1 % on the step; two sessions with at least half the sets missed hold the weight. Accepting a set-adjust "lower" makes the
  remaining sets MISS against the original prescription (correct: the prescription was too heavy).
- **Why:** a measured accuracy figure for the report, and a way for the maths to adapt to the user.
- **Evidence:** `domain/history/PrescriptionAccuracy.kt`, `domain/overload/Calibration.kt`; `PrescriptionAccuracyTest`, `CalibrationTest`,
  `MigrationTest.migrate14To15`; `docs/reports/prescription-accuracy-report.md`; commit `d7cf3bd`.
- **Supervisor approval:** **approved** (recorded in `docs/meetings.md`). Calibration changes the prescription rule per user. 30 days, 20 sets, +1 % and the half-miss share
  are design defaults.

## 25. Plateau note

- **Proposal said:** nothing on stalls.
- **Built:** when the best estimated 1RM of the last 4 sessions is less than 1 % above the best of the earlier sessions (at least 6
  sessions in 120 days, last one within 14 days), the Workout screen shows a note with Swap exercise / Not now (28-day snooze, also on
  Today) and Today may show one "stalled" insight. Prescriptions are not changed. Limitation: Red and deload sessions are not excluded.
- **Evidence:** `domain/history/Plateau.kt`; `PlateauTest`, androidTest `PlateauFlowTest` (end to end, passed on the test emulator);
  `docs/reports/plateau-report.md`; commit `f9ab2f1`.
- **Supervisor approval:** tell the supervisor. 4 sessions, 1 %, 120 days and 28 days are design defaults.

## 26. Starting-weight suggestion

- **Proposal said:** a first-time exercise asks for a starting weight (the AI never gives weights).
- **Built:** a local estimate from related lifts (same muscle group, equipment class and compound flag, last 90 days): the lowest
  related e1RM x 0.8, inverted with the same Epley formula at the bottom of the rep range, rounded down to the step. Shown as
  "Suggested start: ... estimated from your <exercise>" with a Use button; never prefilled without a tap. Without related history:
  "pick a weight you could lift for about N reps". Not counted as a prescription in section 24.
- **Evidence:** `domain/overload/StartingWeight.kt`; `StartingWeightTest`, androidTest `StartingWeightFlowTest`;
  `docs/reports/starting-weight-report.md`; commit `e5e893e`.
- **Supervisor approval:** tell the supervisor. The AI still never gives a weight. 0.8 and 90 days are design defaults.

## 27. Usability changes from owner testing (17-18 Nov)

- **Built:** routine builder titled "New routine" vs "Edit routine", picker defaults, day drag-to-reorder and a day menu
  (`routine-editor-polish`, `5794f7b`); later sets show the earlier set's weight in grey and a tick logs it (`set-weight-fill`,
  `c430602`); a "Recent readiness" list and a Readiness screen with a back bar and one result card (`readiness-history`,
  `readiness-screen-refresh`, `a1cad64`).
- **Why:** found by the owner while testing a fresh profile on the test emulator; screenshots and reasons in the chat of 17 Nov.
- **Supervisor approval:** no. No change to scope or maths.

## 28. Exercise guidance (planned; spec `docs/exercise-guidance-spec.md`)

- **Proposal said:** nothing on teaching the movements.
- **Planned:** for every strength exercise in the library (184), a "How to do it" card in the exercise detail and a sheet on the
  Workout screen: muscles worked (primary and secondary), 3 to 5 numbered steps and one common mistake. A "Hear instructions" button
  reads the same text aloud with Android's on-device text-to-speech, only when tapped (no voice anywhere else). Short silent videos
  filmed by the owner for a few main lifts; the rest are future work. Content is a bundled file (`app/src/main/assets/exercise_guides.json`):
  no Room change, no AI call, no new dependency.
- **Why:** the supervisor's rule for new features (20 Nov, `docs/meetings.md`): add what makes the app more beginner-friendly for
  people of any age who want to get fit. Fitbod shows text instructions and muscle groups but has no voice guidance.
- **Evidence:** to be filled from `docs/reports/exercise-guidance-report.md` (tests, androidTest `ExerciseGuideFlowTest`, commit).
  The cue text was drafted with AI help and checked by the owner (`docs/exercise-guides-review.md`); this is disclosed in `docs/dev-log.md`.
- **Supervisor approval:** covered by the beginner-friendly rule. No change to scope boundaries, maths or AI payloads.

## 29. Beginner Red hold (spec `docs/beginner-red-hold-spec.md`, 22 Nov)

- **Proposal said:** Red = -15 % load, two Reds in a row = deload, for every user.
- **Built:** for simplified-mode beginners (NEW/SOME, RIR hidden), a Red with no Red heart-rate reading (check-in and/or effort only,
  `Assessment.redFromSelfReportOnly`) holds weight and reps (`prescribeBeginner(holdOnRed)`), deload included. The flag and streak are still
  saved as Red. The long-break rule treats the hold like Yellow (28+ days: -10 %). The Readiness screen and Today card say "Hold load and
  reps"; history rows say "Loads held (based on how you felt)". CONSISTENT/RETURNING, "Show RIR (advanced)", bodyweight reps, cardio and demo are unchanged.
- **Why:** a beginner often has no wearable, so their Red rests on what they told the app. A strong reaction (-15 %) to a weak signal
  punishes honesty. Approved by the owner 21 Nov.
- **Evidence:** `BeginnerRedHoldTest` (spec cases 1-13, truth table), `ReadinessPresentationTest`, `ReadinessHistoryHoldTest`; report `docs/reports/beginner-red-hold-report.md`.
- **UI follow-up (22 Nov, spec `docs/beginner-red-hold-ui-spec.md`):** the Workout header says "Red, holding weights today", the Readiness
  button says "Choose today's workout", and the Today "deload due" insight is not shown for a beginner hold. Found by the first Maestro run
  of the owner checklist; tests `PrescriptionCalloutTest` (readinessLine beginner hold), `TodayDeloadInsightTest`, `BeginnerRedHoldFlowTest`,
  `maestro/beginner-red-hold.yaml` (115 commands, passed on AutoFit_Fresh).
- **Supervisor approval:** tell the supervisor. No schema, AI or payload change.

## 30. Why this weight (spec `docs/why-this-weight-spec.md`, 22 Nov)

- **Proposal said:** every prescription carries a rationale sentence.
- **Built:** every `OverloadRecommendation` now also carries a structured `PrescriptionReason` (`ReasonCode` + the numbers it needs +
  modifiers CALIBRATION_PUSH / LOADABLE_SNAP / DEMO), set at the same place each rationale string is set; the field has no default, so a
  missed branch is a compile error. `presentation/workout/ReasonText.kt` words it (`reasonText`, `basedOnText`, `readinessCauseOf`: the signal
  that set today's flag, in the evaluator's worst-signal order). The Workout callout shows the plain sentence instead of the engineer-speak
  rationale; tapping it expands "Based on: last session ... · today: ...". Simplified mode never shows RIR/e1RM/tier/baseline/surplus.
  `rationale` and every number are unchanged.
- **Beyond the spec list:** one extra code, BEGINNER_HOLD_TOP_OF_RANGE, for a beginner branch that cannot be reached today (kept so the
  mapping stays exhaustive); a Red or long break on a re-based set keeps the Red/long-break code and carries the re-based facts, so the sentence
  still says the weight is an estimate.
- **Why:** the beta asks "did you understand why the app picked your weights, and did you trust them?". A coach says what changed, why and
  what it was based on; a code per branch also lets tests check the reason branch by branch.
- **Not changed:** Today's "Up next" card (it does not compute per-exercise prescriptions); note for later.
- **Supervisor approval:** tell the supervisor. No schema, AI or payload change.

## 31. Done as planned (spec `docs/done-as-planned-spec.md` + owner decision in `docs/done-as-planned-followup-spec.md`, 23 Nov)

- **Spec said:** an untouched prescribed row with an EMPTY RIR field fills the target RIR on tick, saved as `RirSource.PLANNED`.
- **Code had:** the RIR field is already prefilled with the target, so an untouched tick was saved as a typed (LOGGED) RIR and counted as
  evidence. **Owner decision (option A, 22 Nov):** keep the prefill; a `touched` flag on the row (any typed, set-adjusted, carried-forward
  or ghosted change) separates "as planned" from typed; retyping the same number counts as typed.
- **Built:** `RirSource.PLANNED` (existing TEXT column, no schema change); the tick in non-simplified mode saves PLANNED for an untouched
  prescribed row and shows "as planned" under it; untick clears it; resume restores it from the stored source; edit mode turns an edited
  PLANNED set into LOGGED. `LoggedSet.outcome()` returns null for PLANNED (accuracy card, per-exercise line, evaluation CSV);
  `sessionRirDelta` and the session effort figure skip PLANNED.
- **Not changed:** prescription inputs. Reference set, bodyweight overload and history routine read PLANNED sets as before (owner decision);
  calibration (`getRecentSessionOutcomes`) still scores them (auto-decided 23 Nov, follow-up spec: "prescription outputs must not change").
  Beginners unchanged.
- **Consequence to know:** a session where every set is PLANNED has no RIR signal, so without heart rate or a check-in the next readiness is
  Yellow ("no data", CLAUDE.md rule 6) instead of the Green an assumed on-target RIR used to give.
- **Why:** an assumed RIR is not evidence; counting it inflated accuracy (every untouched set scored HIT) and kept readiness Green on no data.
- **Supervisor approval:** tell the supervisor. No schema, AI or payload change.

## 32. Post-deload reference (spec `docs/post-deload-spec.md`, owner decision 23 Nov on ui-ux-review #7-#9)

- **Spec said:** the session after a deload must not treat the deload sets as a performance drop; a beginner Red hold must never sit next
  to a cut; a deload set done as prescribed must not raise "harder than planned".
- **Code had:** the previous session was always the reference. A deload (65 x 4 after 80 x 8) is below the rep range, so the next session
  re-based from it (about 59 kg, card "Adjusted to the 6-10 rep range"); the beginner rule saw a miss and fell to the re-base path, which
  cut on Red even with `holdOnRed`; `suggestSetAdjustment` compared deload reps with `repMin`.
- **Built:** `domain/overload/PostDeload.kt`: `isDeloadSession(row)` (RED and streak >= `CONSECUTIVE_RED_FLAGS_FOR_DELOAD`, no row = not a
  deload) and `selectReferenceSession` (newest non-deload session; all deloads or none = newest, as before). A read-only DAO query lists
  the exercise's completed sessions; `WorkoutRepository.getReferenceSessionSets` and `buildPerformanceLogForExercise` use the chosen
  session only when a deload was skipped, so every other history reads exactly as before. The Workout prescription, the Demo preview and
  the why-this-weight facts read the reference session; the "Previous" column still shows the real last session. Days-since (long break)
  still counts from the most recent session. The re-base path now holds on a beginner Red hold (MAINTAIN, beginner-hold reason); the
  long-break rule treats that hold like Yellow. `suggestSetAdjustment(prescribedReps)`: on a deload day the reps test is
  `loggedReps < prescribedReps`.
- **Choices beyond the spec:** a session's day is its FINISH date (FinishWorkoutUseCase files the readiness row under the finish day, so a
  session across midnight is still found); calibration still reads the last two sessions including a deload (spec silent; a deload done as
  prescribed scores HIT and does not push).
- **Side effects to know:** (1) on a deload day whose prescribed reps are at or above `repMin`, a set in range but short of the prescription
  now prompts DOWN (the reps test is against the prescription, as 2.6 says). (2) A simplified beginner's self-report Red with a deload streak
  HOLDS weights but its row is still RED + streak, so the next session skips it too: an effort tap from that held session is not read. The
  weights are the same (the hold copied the reference); marking hold sessions as non-deload would be a follow-up decision.
- **Test changed (spec §0):** `BeginnerRedHoldTest.case13` "re-bases and cuts as today" (REDUCE_LOAD 31.25 kg) -> "re-bases and holds"
  (MAINTAIN 36.25 kg x 8, BEGINNER_RED_HOLD).
- **Owner acceptance (24 Nov):** the owner accepted this change and the `BeginnerRedHoldTest.case13` change above, which was auto-decided
  during the overnight run (CLAUDE.md §8); merged into master at `be6c86e`.
- **Why:** a deload is planned recovery; compounding it punishes the user for following the plan.
- **Supervisor approval:** tell the supervisor. No schema, AI or payload change.

## 33. No-data readiness headline (spec `docs/ui-polish-v2-spec.md` rule 8, ui-ux-review #10, 23 Nov)

- **Spec said:** when readiness is Yellow only because nothing is known (`hasData` false), the headline reads "No data yet: holding steady"
  instead of "Moderate fatigue", and the effect line agrees ("Holding loads"). The Yellow default itself (CLAUDE.md rule 6) is unchanged.
- **Built:** `stateHeadline(level, hasData)` and `prescriptionHeadline(..., hasData)` in `ReadinessPresentation.kt`, used on Today and Readiness.
- **Choice beyond the spec:** the effect line keeps "Hold load, add one rep" in simplified mode, because a no-data Yellow does not freeze
  beginner progression (CLAUDE.md §4), so "Holding loads" would be untrue there. The headline is the same for everyone.
- **Why:** "Moderate fatigue" claimed a body state the app had no evidence for; the rule is unchanged, only its wording is honest now.
- **Supervisor approval:** tell the supervisor. Wording only; no prescription, readiness decision, schema or AI change.

## 34. Accounts: Google and Email/Password sign-in with Firebase (spec `docs/google-signin-spec.md` + addendum, owner 24 Nov)

- **Proposal said:** no accounts; the app is local-only.
- **Built:** a sign-in gate in front of the whole app shell (`presentation/auth/AuthGateHost`). Signed out -> Sign in (Continue with
  Google via Credential Manager, or email and password; Create account; Forgot password); a password account with an unverified email ->
  Verify your email (Resend with a 60 s cooldown, I've verified, Sign out); otherwise the app opens and a first run still goes to profile
  setup (`domain/auth/AuthGate.kt`: `authGate`, `decideStart`). Profile > Account shows name and email with Sign out and Delete account
  (re-authentication when Firebase asks; "Erase data on this phone" unchecked by default). The password rule "At least 8 characters,
  including a number." is always shown under the password field on Create account, checked locally before any call, and Firebase's policy
  error maps to "Use at least 8 characters, including a number." `applicationId` is now `com.autofitmy` (namespace unchanged).
- **Choices beyond the spec:** Firebase BoM 34.19.0 and googleid 1.2.0 instead of the newest releases (BoM 35.x and googleid 1.2.1 are
  compiled with Kotlin 2.4, which the built-in Kotlin 2.2 compiler cannot read); the Verify-screen cooldown starts when the screen opens;
  "Erase data on this phone" uses the system wipe (`ActivityManager.clearApplicationUserData`), which also closes the app.
- **Local-first stays true:** signing in uploads nothing; Firebase holds only the account (security audit, update 24 Nov, row G1).
- **Why:** the lecturer requires an account system (security marks); the API proxy and circles will verify the Firebase ID token.
- **Supervisor approval:** **Yes** (new scope: accounts and a cloud identity provider). Summary row 34 to add after rows 29-33 are merged.

## 35. API key moved behind a proxy: release builds carry no Claude key (spec `docs/api-proxy-spec.md`, owner 24 Nov)

- **Proposal said:** the app calls the Anthropic API directly; the key ships in the APK via `BuildConfig` (accepted FYP trade-off).
- **Built:** a Cloudflare Worker (`backend/proxy/`, TypeScript) at `api.autofitmy.com`. The app sends the SAME Messages API request with
  `Authorization: Bearer <Firebase ID token>` instead of a key. The Worker verifies the token (Google's public keys, RS256, audience and
  issuer = the Firebase project, not expired, verified email), checks a closed-beta tester list (KV `TESTERS`), allows only the app's two
  models, `max_tokens` <= 8192, no streaming or tools, bodies <= 200 KB, and a monthly budget per user (60 calls / 600,000 input tokens,
  KV `USAGE`), then forwards to Anthropic with the key held as a Worker secret and returns the reply unchanged. It logs only route,
  status, a uid hash prefix and token counts. Android: `AiTransport` (Proxy by default; Direct only for a debug build with
  `USE_DIRECT_KEY=true`), one forced token refresh on a proxy 401, and three new messages: "Please sign in again.", "AutoFit is in a closed
  beta. Email hello@autofitmy.com to join.", "You've used this month's AI routines. Your workouts still adapt as normal."
- **Choices beyond the spec:** two new `AiFailureReason` values, `NOT_A_TESTER` and `MONTHLY_LIMIT` (owner Q2 A), so each refusal has
  its own wording and the AI evaluation run stops on them like AUTH; a release build uses the proxy even if a key were compiled in by
  mistake; Google's keys are cached for the Cache-Control max-age with a small local fetcher (jose's remote key set ignores that header).
- **Unchanged:** the hybrid boundary (the proxy adds no AI logic, maths or data), token pruning (same request body, tested), the
  hallucination guardrail, schema validation, cache-first swaps and model strings.
- **Why:** anyone with the APK could extract the key and spend the owner's credits; required before outside testers (closed beta) and
  any iOS build. Supersedes the "API key ships in the APK" trade-off once the owner deploys the Worker (security audit row 9, update below).
- **Supervisor approval:** tell the supervisor (security improvement; new cloud component, no new data leaves the phone).

## 36. Profile hub and Today reorganised after a design review (spec `docs/profile-today-polish-spec.md`, owner 24 Nov)

- **Before:** Profile had the account in a boxed card mid-screen, two visual systems (cards, then a flat list), six rows with no headers and
  a red "Delete account" on the main screen. On Today, "See details", "Choose another day" and "Start an empty workout" read as plain text,
  the light-theme Up next card was solid black (heavier than the readiness card), and insights were bullet dots in grey boxes.
- **Built:** Profile opens with an identity header (initials circle, name, email; tap -> new Account screen), then TRAINING / DATA / APP
  sections of plain rows (Training profile shows "Consistent · 3 days · Full gym" and opens Edit profile), Sign out at the bottom. The
  Account screen shows the provider ("Signed in with Google / email"), Sign out, and Delete account last in the error colour; the dialogs and
  `AccountViewModel` are unchanged. Today: those three text actions get a trailing chevron and a 48 dp target (`TextAction(showChevron)`,
  opt-in), the light Up next card uses the card surface with dark text and the Ink button (dark theme unchanged), and insights are small
  cards with an icon by kind (trend up, goal met, tip).
- **Choices beyond the spec:** a new `profile_edit` tag (the hub's "Edit" had no tag; no id renamed); the Up next caption uses `TextBody`
  because `TextSecondary` is ~4.2:1 on the card surface; the Streak insight ("weeks in a row on target") counts as a goal met; the Account
  screen keeps the bottom bar like How AutoFit uses AI; the hub no longer lists the training goal (the spec's summary is
  experience, days and equipment; the goal stays in Edit profile). Numbered 36 because api-proxy took 35.
- **Why:** match platform conventions (Material 3 profile patterns) so the screens read at a glance; layout and wording only.
- **Supervisor approval:** tell the supervisor. No training rule, readiness, prescription, data or schema change.

