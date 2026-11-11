# Before the supervisor meeting: checklist

Save as `docs/supervisor-meeting-checklist.md`. Tick each box. Bring this file (or print it) to the meeting.

## A. Put the project on GitHub (version 1.0.0)
- [ ] **Check for secrets first.** In the Android Studio terminal:
  - `git status` (everything committed? `local.properties` must NOT be listed as tracked)
  - `git ls-files | findstr /i "local.properties .jks .keystore"` -> must print nothing
  - `git log -p --all | findstr /i "sk-ant"` -> must print nothing (an Anthropic key starts with `sk-ant`). If it prints anything, STOP and bring it to the design chat before pushing: the key must be revoked in the Console and removed from history.
- [ ] Set the app version: in `app/build.gradle.kts`, `versionName = "1.0.0"` (and `versionCode = 1` if not already). Build, run unit tests, commit: `Release 1.0.0`.
- [ ] Tag it: `git tag -a v1.0.0 -m "Feature-complete build before supervisor review"`
- [ ] On github.com: New repository -> name `AutoFit` -> **Private** -> do NOT add a README, .gitignore or licence (the project already has files).
- [ ] Connect and push:
  - `git branch -M main`
  - `git remote add origin https://github.com/<your-username>/AutoFit.git`
  - `git push -u origin main`
  - `git push origin v1.0.0`
- [ ] Optional: invite your supervisor as a read-only collaborator (shows progress and the commit history).
  Why private: university IP policy covers FYP work, and the repo describes how the API key is used.

## B. Measure the NFRs (evidence for NFR-01 and NFR-02)
- [ ] Run the measurement prompt (in plan mode; text at the end of this file). It adds token logging (debug only), the 50 ms timing test and the history-size test.
- [ ] Check the plan: debug-only logging, no payload content or key logged, no behaviour change.
- [ ] After it runs: `testDebugUnitTest` and `connectedDebugAndroidTest` pass; note the NFR-01 median / p95.
- [ ] On the emulator (debug build): generate **3 routines** (different profiles: e.g. Home dumbbells 3 days; Gym 4 days; Gym 5 days) and do **3 AI swaps** (exercises not in the swap cache).
- [ ] Settings (debug) -> Export AI usage -> copy the numbers into `docs/reports/nfr-evidence.md`.
- [ ] Fill in the table:
  | Call | Runs | Input tokens (min-max) | Output tokens | Of which: pruned history |
  |---|---|---|---|---|
  | Routine generation | 3 | | | (from the test) |
  | Swap | 3 | | | 0 (no history sent) |
- [ ] Draft the NFR-02 reframing (fill in your numbers):
  > "NFR-02 is refined into two measurable parts. (a) The pruned workout history in each routine request stays under 350 tokens (measured: __ tokens), which is the part token pruning controls. (b) The total request is reported per call type (routine generation: __ to __ input tokens; swap: __), because the request must also carry the equipment-filtered allowed-exercise list (needed for the fail-closed hallucination guardrail) and the generation rules. Swap requests send no history at all."
- [ ] Commit the measurements (`NFR measurements`) and push.

## C. Demo ready (5 minutes)
- [ ] Emulator with realistic data: 2-3 weeks of history (use Finish -> Set manually to backdate workouts), an active routine, a PR, measurements, the debug seeder for Green / Red readiness.
- [ ] Walkthrough order: Today -> readiness ("Based on") -> start workout (warm-ups, loadable weights, rest timer, swap sheet) -> finish animation -> History / progress chart -> Routines (AI generation with the guardrail) -> Profile.
- [ ] Airplane mode: show a workout and a cached swap working offline (NFR-03).
- [ ] Have open: `docs/reports/test-inventory.md` (555 tests), `PROJECT_STATE.md`, `docs/fyp-alignment.md`, `docs/training-principles.md`.

## D. Documents to bring
- [ ] **Progress summary (1 page):** what is built vs the portfolio objectives 1-4 and FR-01..07 (FR-01 age/gender is the known gap, planned in profile-v2).
- [ ] **Design changes since Project I with reasons** (`fyp-alignment.md` section 3).
- [ ] **NFR evidence** table + the reframing draft (section B above).
- [ ] **Updated timeline** to submission. Check the real dates on Google Classroom first: test plan, system preview, final system testing, draft report + poster, final report, digital submission.
- [ ] **Draft AI-use disclosure** (to agree the wording):
  > "Generative AI was used in this project as follows. Anthropic's Claude (chat) was used to discuss design options and to draft implementation specifications from the author's requirements and decisions; Claude Code was used to implement those specifications in the codebase. The author defined the requirements and training principles, made all design decisions, reviewed every implementation plan before approval, tested every change on the emulator, and verified the results with automated tests (555 at version 1.0.0). All specifications, implementation reports and the commit history are retained as evidence. The Claude API is also a component of the application itself (routine generation and exercise substitution)."
- [ ] `docs/dev-log.md` started (a few lines per feature, in your own words).

## E. Questions to ask (write the answers down)
1. Is my AI-assisted workflow acceptable, and how should the disclosure and the Declaration be worded?
2. **Cardio blocks**: approve as a scope extension, or keep resistance training only (cardio as future work)?
3. **Weekly adherence review** (AI proposes an easier routine within limits set on the phone; user accepts or keeps): approve?
4. **NFR-02**: is the reframing above acceptable?
5. Report: which chapters are required for Project II (Ch 5 Implementation & Testing, Ch 6 Evaluation/Deployment, Ch 7 Conclusion?), and may Chapters 1-4 be updated to the final design?
6. Testing: is scenario-based testing by me enough, or do you expect UAT with users? (UAT with TAR UMT students needs Faculty Ethics Committee approval.)
7. Test plan format and the final system testing date/arrangements.
8. Presentation: format and date; poster template deadline.

## F. Right after the meeting
- [ ] Write minutes in `docs/meetings.md`: date, attendees, feedback, decisions, actions with dates (evidence for Progress Review D1-D4).
- [ ] Update `docs/fyp-alignment.md` section 7 and tell the design chat the decisions (cardio yes/no, adherence yes/no, NFR-02 wording).
- [ ] Then run in order: `profile-v2` -> `routine-prompt` -> `adherence-review` (if approved) -> `cardio` (if approved) -> the rest of `nfr-release` (sections 4-5).

---
## Measurement prompt (paste into Claude Code, plan mode)
```
Read docs/nfr-release-spec.md and implement ONLY sections 1, 2 and 3 (NFR-01 timing test, NFR-02 token usage logging and the history-size test, NFR-03/04/05 evidence file). Skip sections 4 and 5 (release build, README) for now.
Follow section 0 ground rules and CLAUDE.md. Token logging is debug-only, never logs payload content, headers or the key, and does not change any behaviour. Plan first.
Run assembleDebug, testDebugUnitTest and connectedDebugAndroidTest (emulator running), report real counts, do not commit, write docs/reports/nfr-measure-report.md and create docs/reports/nfr-evidence.md with the tables and the offline test script.
```
