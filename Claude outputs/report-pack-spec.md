# report-pack spec (traceability, design changes, diagrams; REPORT ONLY)

Run in plan mode with **Claude Fable 5.2** selected (`/model`). **Change no code, build files or existing docs.** Write only the three new
files below. No emulator, no API calls, no commit. Never read `local.properties` or `docs/private/`.

## Inputs
`docs/proposal/Form_2_Proposal.docx` (the FYP1 proposal; read it with any available tool, e.g. unzip + XML, or pandoc if installed),
`CLAUDE.md`, `docs/PROJECT_STATE.md`, `docs/training-principles.md`, `docs/fyp-alignment.md`, the specs in `docs/` and the reports in
`docs/reports/` (including `nfr-evidence.md`, `security-audit.md`, `ai-evaluation-results.md`, `code-review-fable.md`), and the code.
Every claim must be verified in the code (file:line) or in an evidence file; mark anything you cannot verify as **unverified**.

## Output 1: `docs/report/traceability.md`
- Table A, **proposal -> build**: one row per function, claim or requirement in the proposal (each critical function and its sub-points,
  the readiness levels and their percentages, the 2.5-5 % progression, Health Connect and the 7-day RHR baseline, token pruning,
  live substitution, the hybrid architecture, offline use, the testing approach (UAT), the deployment step, the schedule, the SDG claim).
  Columns: proposal text (short) | status (built as proposed / changed / added / dropped / pending) | where in the code | tests that
  prove it | evidence file | note.
- Table B, **beyond the proposal**: every feature built that the proposal does not mention (for example cardio, four experience levels and
  beginner mode, Strong import, build from history, routine folders and drag, edit workout, workout flex, demo mode, structured outputs
  with a repair call, gentle reminders, the evaluation runner, backup rules). Same columns.
- Table C, **non-functional requirements**: NFR-01 to NFR-05 with the measured result and the evidence file.

## Output 2: `docs/report/design-changes.md`
One section per change since the proposal: what the proposal said, what was built, why (the reason recorded in the specs, reports or
principles), the evidence, and whether the supervisor must approve it. Include at least: cardio (scope), experience levels and daily
activity (replacing "occupation"), the readiness numbers (proposal "10-20 %" vs built -15 % / deload -20 % and reps x0.7; sets never
increased), structured outputs and the local structure checks with one repair call, beginner mode without RIR, the adherence review
(pending approval), the testing approach (UAT vs automated tests, evaluation, audits and the test plan), the schedule (proposal FYP2 dates
vs the real deadlines), and anything else you find.

## Output 3: `docs/report/diagrams.md`
Mermaid diagrams generated from the actual code (name the classes and files they come from under each diagram):
1. Layered architecture (presentation / domain / data, the DI root, the external systems: Room, Health Connect, Claude API).
2. Hybrid boundary data flow: what stays on the phone, exactly which fields are sent for generation and for swaps, what comes back.
3. Readiness and overload decision flow (signals -> fusion -> flag -> prescription, including Yellow cap, Red, deload, beginner and
   bodyweight paths, unevaluated = Yellow).
4. AI generation pipeline with every guardrail and every failure path (as in `code-review-fable.md` section 3.1).
5. Room v13 entity-relationship diagram (tables, keys, the deliberate "no foreign key" links).
Check that each diagram is valid Mermaid syntax.

## Finish
Print a five-line summary in the terminal: number of rows per table, number of unverified items, and the three file paths. Do not commit.
