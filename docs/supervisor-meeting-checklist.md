# Before the supervisor meeting: checklist

Updated 13 Nov 2026. Tick each box. Bring this file (or print it) to the meeting.

## A. Put the project on GitHub (version 1.0.0)
- [ ] **Check for secrets first** (Android Studio terminal):
  - `git status` -> clean; `local.properties` and `docs/private/` must NOT be listed.
  - `git ls-files | findstr /i "local.properties .jks .keystore docs/private"` -> must print nothing.
  - `git log -p --all | findstr /i "sk-ant"` -> must print nothing (an Anthropic key starts with `sk-ant`). If it prints anything, STOP and bring it to the design chat before pushing: the key must be revoked in the Console and removed from history.
- [ ] `versionName = "1.0.0"` (nfr-release sets this; otherwise do it by hand), build, unit tests, commit `Release 1.0.0`.
- [ ] Tag: `git tag -a v1.0.0 -m "Feature-complete build before supervisor review"`
- [ ] github.com -> New repository `AutoFit` -> **Private** -> no README, .gitignore or licence.
- [ ] `git branch -M main`, `git remote add origin https://github.com/<your-username>/AutoFit.git`, `git push -u origin main`, `git push origin v1.0.0`.
- [ ] Optional: invite the supervisor as a read-only collaborator.
  Note: app code from cardio to routine-prompt was committed in one go on 12 Nov (`d075bab`); the specs and reports show the order of work.

## B. NFR evidence (bring what you have; nfr-release completes it)
Already measured from the debug log (12 Nov, real API `usage` numbers):

| Call | Runs | Input tokens | Output tokens | Pruned history in the request |
|---|---|---|---|---|
| Routine generation, Home profile | 3 | about 7,750 | 1,300-1,600 | about 300 (2 workouts x 6 exercises, measured by test) |
| Routine generation, Gym profile | 3 | about 10,400 | 1,600-2,300 | about 300 |
| Swap | 3 | about 300 | about 35 | 0 (no history sent) |

Reliability result (same log): with prompt v2, **3 of 5** generations needed the automatic repair call (8 API calls for 5 taps) because the
prompt's suggested rep ranges contradicted a hard rule; after the fix (prompt v3), **0 of 9**. Nothing invalid was ever saved.
- [x] NFR-01 maths timing: median 0.8 ms, p95 3.3 ms, budget 50 ms (debug build, emulator; `docs/reports/nfr-evidence.md`).
- [ ] NFR-02 reframing to agree:
  > "NFR-02 is refined into two measurable parts. (a) The pruned workout history in each routine request stays under 350 tokens (measured: about 300), which is the part token pruning controls. (b) The total request is reported per call type (routine generation: about 7,750 to 10,400 input tokens; swap: about 300), because the request must also carry the equipment-filtered allowed-exercise list (needed for the fail-closed hallucination guardrail) and the training rules (about 2,500 tokens). Swap requests send no history at all."

## C. Demo ready (5 minutes)
- [ ] Emulator with realistic data: the imported Strong history (462 workouts), an active routine, a PR, measurements, the debug seeder for Green / Red readiness.
- [ ] Walkthrough: Today -> readiness ("Based on") -> start workout (warm-ups, loadable weights, rest timer, swap sheet, remove an exercise) -> finish animation -> History / progress chart (ranges) -> Routines (AI generation; gentle reminders) -> Profile (experience levels, import).
- [ ] Beginner view: switch the profile to NEW to show the no-RIR layout with Easy / Good / Hard.
- [ ] Airplane mode: a workout and a cached swap working offline (NFR-03).
- [ ] Have open: `docs/PROJECT_STATE.md`, `docs/reports/test-inventory.md`, `docs/fyp-alignment.md`, `docs/training-principles.md` (v0.5).

## D. Documents to bring
- [ ] **Progress summary (1 page):** built vs portfolio objectives 1-4 and FR-01..07 (FR-01 age / gender is now done: profile-v2).
      Tests: **1033 JVM unit tests + 92 instrumented, all passing** (13 Nov).
- [ ] **Design changes since Project I, with reasons** (`fyp-alignment.md` section 3): cardio, four experience levels, beginner mode without RIR,
      structured outputs with local structure checks and one repair call, Strong import, edit workout.
- [ ] **NFR evidence** (section B).
- [ ] **Updated timeline:** code freeze 21 Nov; report from then; check the real dates on Google Classroom (test plan, system preview, final
      system testing, draft report + poster, final report, digital submission).
- [ ] **Draft AI-use disclosure** (to agree the wording):
  > "Generative AI was used in this project as follows. Anthropic's Claude (chat) was used to discuss design options and to draft implementation specifications from the author's requirements and decisions; Claude Code was used to implement those specifications in the codebase. The author defined the requirements and training principles, made all design decisions, reviewed every implementation plan before approval, tested every change on the emulator, and verified the results with automated tests (1,033 unit and 92 instrumented tests at version 1.0.0). All specifications, implementation reports and the commit history are retained as evidence. The Claude API is also a component of the application itself (routine generation and exercise substitution)."
- [ ] `docs/dev-log.md` started (a few lines per feature, in your own words).

## E. Questions to ask (write the answers down)
1. Is my AI-assisted workflow acceptable, and how should the disclosure and the Declaration be worded?
2. **Cardio** is already built (local tracking; the AI may add short cardio to routines, minutes and effort only, never weights). Approve as a
   scope extension, or should I hide it and list it as future work?
3. **Weekly adherence review** (not built): approve, given about one week before the code freeze? If not approved now, it becomes future work.
4. **NFR-02**: is the reframing in section B acceptable?
5. Report: which chapters are required for Project II, and may Chapters 1-4 be updated to the final design?
6. Testing: is scenario-based testing by me enough, or do you expect UAT with users? (UAT with TAR UMT students needs Faculty Ethics Committee approval.)
7. Test plan format and the final system testing date / arrangements.
8. Presentation: format and date; poster template deadline.

## F. Right after the meeting
- [ ] Minutes in `docs/meetings.md`: date, attendees, feedback, decisions, actions with dates (evidence for Progress Review).
- [ ] Update `docs/fyp-alignment.md` section 7 and tell the design chat the decisions (cardio keep / hide, adherence yes / no, NFR-02 wording).
- [ ] Then: `adherence-review` only if approved AND there is time before 21 Nov; otherwise freeze, finish `nfr-release`, and start the report.
