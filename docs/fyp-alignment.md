# AutoFit: FYP alignment review (5 Nov 2026)

Save as `docs/fyp-alignment.md`. Compares what is built against the approved Project I portfolio, the Project II rubric (BMCS3413/3414, v2025-11) and the FYP handbook. Use it as the checklist for the rest of Project II.

## 1. How Project II is marked (development project: sections A1 + B1)
| Section | Item | Marks | Status / what earns it |
|---|---|---:|---|
| A1 System (50) | Functionality & completeness | 15 | Strong, but FR-01 asks for **age and gender**, which the app does not collect (fix: profile-v2 spec). |
| | Technical implementation quality | 10 | Strong: Clean Architecture, pure domain, fail-closed guardrails, 555 tests. |
| | Reliability & performance | 10 | Tests strong. **NFR-01 (< 50 ms) and NFR-02 (< 350 tokens) have no measured evidence yet** (fix: nfr-release spec). |
| | Usability & interface design | 6 | Strong: mockup-based design system, dark mode, accessibility (reduced motion, contrast). |
| | Problem solving & creativity | 5 | Strong: hybrid boundary, automatic readiness, loadable weights, adherence review. |
| | Integration & deployment readiness | 4 | Weak: no release build, README, install guide or configuration notes (fix: nfr-release spec). |
| B1 Report (30) | Structure (5), Literature (6), Methodology & design (7), Implementation & results (7), Reflection (5) | 30 | Not started for Project II. Needs Ch 5 Implementation & Testing, Ch 6 Evaluation, Ch 7 Conclusion, updated Ch 1-4. |
| C Presentation (10) | **Response to questions 6**, preparation 2, demo 2 | 10 | Q&A is 6 of 10: you must explain every feature yourself (dev log). |
| D Progress (10) | Planning 3, initiative 3, feedback 2, professionalism 2 | 10 | Meet your supervisor at least twice a month; show the updated plan and the specs/reports as evidence. |
Note printed on the rubric: **"Unethical use or failure to disclose the use of generative AI may result in a reduction of marks or further disciplinary action."**

## 2. Scope check against the approved portfolio
The handbook says major changes after approval need the **supervisor's prior approval**.
| Item | In the approved portfolio? | Action |
|---|---|---|
| Readiness engine, RHR + RIR, flags, overload, Health Connect, Room, AI routine generation, swaps, swap cache, master-list guardrail, token pruning | Yes (objectives 1-4, FR-01..07) | Done. |
| Lifestyle / occupation in routine generation | Yes ("based on user age, lifestyle occupation, equipment access and fitness goals") | Being added (daily activity). Good alignment. |
| **Age and gender** in onboarding | Yes (FR-01) | **Missing. Add now** (profile-v2). |
| History, dashboard, multiple routines, resume, library, warm-ups, plates, dark mode, rest notification | Not listed, but supporting features inside the same scope | Fine; mention as enhancements in Ch 5. Tell the supervisor. |
| **Cardio blocks** | **Conflicts**: out-of-scope says the app "focuses exclusively on resistance training" | **Get written supervisor approval first**, or drop it (future work). The cardio spec is now separate and on hold. |
| **Weekly adherence review (AI job c)** | Partly: objective 3 says "personalized routines"; the revision is new behaviour | Ask the supervisor; it is a strong creativity point (A5). |
| Body measurements | Not listed; caloric tracking is out of scope, measurements are not calories | Mention to the supervisor; low risk. |

## 3. Design changes since Project I (document each with a reason in Ch 4/5)
1. RHR thresholds: the portfolio's Algorithm 1 uses an absolute delta (<= 3 / <= 7 bpm); the app uses a **percentage** deviation (<= 3 % / <= 7 %). Reason: scales with different baselines.
2. No-data fallback: the portfolio returns **Green**; the app uses **Yellow** (hold). Reason: no evidence must never increase load (safety).
3. Experience levels: portfolio Beginner / Intermediate / Advanced (+1 %); app now four descriptive levels mapped to two progression tiers; no Advanced (out of the target audience "beginner to intermediate").
4. Yellow: portfolio 0 %; app +1 rep if the RIR target was met, else hold.
5. Readiness is assessed automatically from logged sets and Health Connect (no manual RIR entry); saved once per finished workout.
6. Swap: candidates prepared locally; the AI only picks one; cache re-checked against current equipment.
7. Barbell prescriptions rounded to loadable weights after the overload maths.
8. NFR-05 says "Android 8.0 (API level 25)"; Android 8.0 is **API 26** (the app's minSdk). Correct the text.
9. Schedule: the portfolio planned final submission for 26 Oct 2026; explain the revised timeline (D1 Planning).

## 4. NFR evidence needed (A3)
- NFR-01: measure readiness + overload execution time (median and p95) on the emulator; target < 50 ms.
- NFR-02: "< 350 tokens per request" is not achievable for the whole request once the allowed-name list and the principles prompt are included. Measure real `usage.input_tokens` per call type and **reframe** the NFR with the supervisor: e.g. the pruned history portion stays under 350 tokens, total request size reported per call type, with the reasons (guardrail needs the allowed list; quality needs the principles).
- NFR-03 offline: a scripted offline test (airplane mode) covering workout logging, readiness, cached swaps, history.
- NFR-04: RHR never leaves the device (already tested in the payload tests; cite them).

## 5. Final system testing (handbook)
Must PASS to pass the FYP. Prepare: a **test plan** with test cases traced to FR/NFR, sample data in the database (use the debug seeder + manual workout times to create weeks of history), the requirements document printed, and the ability to explain the work. A 5-minute presentation comes first.
UAT with real users: if it involves TAR UMT students or a questionnaire, **Faculty Ethics Committee approval is required** first (handbook p.4). Without approval, do UAT-style scenario testing yourself and call it that.

## 6. Generative AI disclosure (do this; it protects your marks)
- Add a "Use of Generative AI" statement (Declaration page or Ch 3 Methodology): which tools (Claude chat for design specs and reviews, Claude Code for implementation, Claude API inside the app), what they were used for, what you did yourself (requirements, design decisions, reviewing plans, emulator testing, all decisions in `docs/training-principles.md`, acceptance of each change), and how outputs were verified (tests, emulator checklists, code review).
- The portfolio declaration says the work is "a result of my own efforts in totality": ask the supervisor how to word it with the disclosure.
- Keep `docs/*-spec.md`, `docs/reports/`, the git history and `docs/dev-log.md` as evidence.

## 7. Action list (in order)
1. Email/meet the supervisor: show progress; ask approval for cardio and the weekly adherence review; agree the NFR-02 reframing and the AI disclosure wording.
2. Run `profile-v2` (age, gender, experience levels, daily activity).
3. Run `routine-prompt`.
4. Run `adherence-review` if approved.
5. Run `cardio` only if approved.
6. Run `nfr-release` (measurements, release build, README).
7. Write the test plan + traceability matrix; take screenshots; start the report chapters; keep the dev log daily.
