# maestro-smoke-suite (Ch5 note)

- Built: 12 independent Maestro smoke journeys (today, readiness matrix, log and finish, history, progress, routine editor, offline swap, settings, check-in, beginner no-jargon, rotation, plates), 7 shared subflows, README and a test-plan table.
- Why: only two spec flows existed; regressions in parts no spec touched went unseen. The suite makes no AI call, so it is free to run nightly.
- Tests: smoke tag passed twice in a row on AutoFit_Fresh (12/12, 12/12); `regression.ps1 -Quick` PASS with 1510 unit tests and 12 flows.
- Runtime: about 27 min for the full suite (target was 15; owner accepted). Per-spec runs use affected flows; full suite once a day.
- Deviation: the rotation flow asserts that a typed, unticked value is reset (workout kept), not preserved; owner accepted 23 Nov, defect ROT-01.
- App code: only test-tag ids (`settings_ask_checkin`, `routine_options_<name>`).
- Screenshots: each flow takes 1-3 via `takeScreenshot`; Maestro saves them under `~/.maestro/tests/<run>/` (not copied into the repo). Spec-flow shots: `docs/reports/screens/beginner-red-hold/`.
