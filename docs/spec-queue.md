# Spec queue

Read by `/run-queue` and `/ship-spec`. Order approved by the owner on 22 Nov (D1); night plan 22 Nov (`claude/overnight-strategy`). Rows 8, 9, 7, 6, 10, 11 approved by the owner 22 Nov 22:10.
Owner merges every ship card (D3). Overnight mode stacks branches; the morning merge train merges them in order (ff-only).
Statuses: `needs-spec` → `awaiting-approval` → `ready` → `running` → `review` → `shipped`; or `blocked` / `stopped`.
Only `ready` rows whose gate is met are run. One spec at a time on the app; `api-proxy` may run in its own worktree.

| # | Spec | Status | Gate before start | Owner action needed | plan-review |
|---|------|--------|-------------------|---------------------|-------------|
| 0 | beginner-red-hold (+ ui follow-up) | shipped (57cad07) | — | — | no |
| 2 | why-this-weight | shipped | — | — | no |
| 8 | workout-test-tags | shipped (merged into master, seen by autopilot 23 Nov 14:30) | — | — | no |
| 9 | maestro-smoke-suite | shipped (merged into master b57d1fe, seen by autopilot 23 Nov 14:30; smoke suite 12/12 twice, regression -Quick PASS; owner accepted rotation reset (option A, 23 Nov); defect ROT-01 + row 12; report docs/reports/maestro-smoke-suite-report.md) | workout-test-tags shipped | — | no |
| 7 | done-as-planned | shipped (merged into master, seen by autopilot 23 Nov 22:34; autopilot 23 Nov 15:35: unit 1532 (+22), androidTest 2/2, maestro done-as-planned PASS, smoke 11/12 (known flaky smoke-readiness-matrix), review CLEAN after 1 fix round; started 14:29, spec/done-as-planned stacked on spec/autopilot-housekeeping; auto-decided: calibration keeps PLANNED; all-PLANNED session gives readiness no RIR signal (option A, owner confirmed 23 Nov); owner decision 22 Nov 23:40: option A, untouched tick saves RirSource.PLANNED via a touched flag; prescription readers unchanged. The "Decision" section of docs/done-as-planned-followup-spec.md overrides done-as-planned-spec.md §1/§2) | — | — | no |
| 6 | roborazzi-screenshots | shipped (merged into master, seen by autopilot 23 Nov 22:34; autopilot 23 Nov 15:56: 34 screenshot tests, unit 1566 (+34) green twice, review CLEAN; spec/roborazzi-screenshots stacked on spec/done-as-planned) | — | — | no |
| 10 | evidence-pack | shipped (merged into master, seen by autopilot 23 Nov 22:34; 23 Nov 16:50: androidTest 128/128, perf 2/2, perf-check, inventory 1,566 JVM + 128 instrumented, NFR evidence, traceability Table E; review CLEAN; spec/evidence-pack on master 3082fac) | — | — | no |
| 11 | ui-ux-review | shipped (merged into master, seen by autopilot 23 Nov 22:34; autopilot 23 Nov 16:28: 21 findings, 6 quick wins, 7 owner decisions, draft docs/ui-polish-spec.md; review FINDINGS fixed; also carries the owner-approved BeginnerRedHoldFlowTest text fix 36b0f62; spec/ui-ux-review stacked on spec/roborazzi-screenshots) | workout-test-tags, maestro-smoke-suite, roborazzi-screenshots shipped or in review (done-as-planned waits for the owner; does NOT block) | — | no |
| 12 | rotation-keeps-input | needs-spec (from defect ROT-01: rotating during a workout returns to Today and drops typed, unticked values; fix keeps the input, then flip the assertion in maestro/smoke-rotation.yaml) | maestro-smoke-suite merged | Vincent: write or approve the spec | no |
| 13 | post-deload | review (autopilot 23 Nov 23:46: unit 1588 (+22), androidTest PostDeloadFlowTest 2/2, maestro post-deload PASS, regression -Quick PASS (12/12), review CLEAN after 1 fix round (opus); spec/post-deload on master; auto-decided: BeginnerRedHoldTest.case13 cut -> hold (spec 2.5, §0)) | — | — | no |
| 14 | ui-polish-v2 | stopped (emulator, autopilot 24 Nov 01:02: every other gate green: unit 1606 (+18), androidTest UiPolishFlowTest 3/3, maestro ui-polish-v2 PASS, review CLEAN after 1 fix round, smoke 11/12 with no failed command; regression -Quick killed for low memory, then AutoFit_Fresh froze during smoke-workout-log-finish; spec/ui-polish-v2 stacked on spec/post-deload) | — | Vincent: cold boot AutoFit_Fresh, run `maestro test maestro/smoke-workout-log-finish.yaml`; pass -> set `review` | no |
| 1 | google-signin | blocked | Firebase Auth: Email/Password ON, enumeration protection ON, password policy and templates (google-signin-spec §6) | Vincent: Firebase console | yes |
| 3 | api-proxy | blocked | Cloudflare account + new Claude API key with a spend limit | Vincent: accounts, key | yes |
| 4 | adherence-review | blocked | api-proxy shipped (its spec makes an AI call via data/ai/; spec says "after the API-key proxy") | — | yes |
| 5 | circles | blocked | google-signin shipped + Firestore enabled | Vincent: Firebase console | yes |
