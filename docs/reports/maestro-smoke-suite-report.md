stacked on: spec/workout-test-tags

# maestro-smoke-suite report

## Plan
- Files: maestro/common/*.yaml (7 subflows), maestro/smoke-*.yaml (12 journeys), refactor beginner-red-hold.yaml and
  why-this-weight.yaml onto subflows, maestro/README.md, docs/test-plan.md. App code: none (TestTags ids only if missing, listed below).
- Order: subflows, flows 1-12, refactor of the two spec flows, README/docs.
- Tests: the flows are the tests (no domain change; no JVM tests). Gate: smoke tag passes twice in a row, <15 min, regression -Quick PASS.
- Risks: flows needing an app change become skipped flows with a reason; emulator state leftovers; Health Connect state.

## Changes
- `maestro/common/` 7 subflows; `maestro/smoke-*.yaml` 12 journeys tagged `[smoke, <area>]`; `beginner-red-hold.yaml` and
  `why-this-weight.yaml` refactored onto the subflows (tags `[spec, <name>]`); `maestro/README.md`; `docs/test-plan.md` smoke table.
- App code (TestTags ids only, no behaviour change), commit e08c515:
  - `TestTags.kt`: `SETTINGS_ASK_CHECKIN` ("settings_ask_checkin") and `routineExerciseOptions(name)` ("routine_options_<name>")
  - `SettingsScreen.kt`: tag on the "ask for check-in" switch
  - `RoutineEditorScreen.kt`: tag on the exercise options button
- Review round 1: appended the two crash/ANR assertions to `beginner-red-hold.yaml`; wrote README, test-plan table and this report.

## Gate output
- Smoke run 1: `12/12 Flows Passed in 27m 6s`. Smoke run 2 (second run, same state): `12/12 Flows Passed in 26m 23s`.
  Every flow passed on its first attempt in both runs; no flow is skipped.
- `scripts\regression.ps1 -Quick`: `Unit tests: PASS (1510)`, `Maestro: PASS (12 flows)`, `REGRESSION: PASS`.
- Runtime: about 27 min against the spec's 15 min target. **Owner decision 23 Nov: accepted.** Per-spec runs use only the affected
  flows (autopilot); the full smoke suite runs once at the end of the day.
- androidTest: not run for this spec (no spec androidTest; app change is two tag ids). Stacked branch: workout-test-tags
  `TestTagsSmokeTest` passed in that spec.

## Review (spec-reviewer, round 1: FIX-NEEDED)
| # | Finding | Handling |
|---|---|---|
| 1 | maestro/README.md missing | Fixed: added |
| 2 | test-plan smoke table missing | Fixed: table added with runtime note |
| 3 | Report incomplete | Fixed: this report |
| 4 | smoke-rotation asserts the reset, spec says typed values kept | **Open for owner**, see below |
| 5 | beginner-red-hold lacks crash assertions | Fixed |

## Choices beyond the spec / deviations
- **smoke-rotation (journey 11):** on AutoFit_Fresh, rotating to landscape returns to Today with "Workout in progress"; the workout
  is kept but the typed, unticked weight is lost. The spec forbids app changes, and `docs/test-plan.md` R01 allows "kept or clearly
  reset". The flow asserts the observed reset (still catches a crash or a lost workout). Recommended: accept (option A). Option B:
  follow-up spec to keep the typed value across rotation, then flip the flow's assertion. Owner to confirm.

## Could not verify
- (none left from review: round 2 ran, see below)
- Nightly `-Full` run with html report (not part of this spec's gate).

## Write-up
design-changes.md draft: "Automated smoke suite. Twelve independent Maestro journeys (tag `smoke`) plus shared subflows cover the
core screens at zero AI cost; `regression.ps1 -Quick` runs them. Full run about 27 min, so specs run only affected flows and the full
suite runs once a day. Rotation during a workout returns to Today and resets an unticked typed value (kept workout); accepted
pending owner confirmation."

KMP rules line: no domain, data or build changes; layering untouched (presentation test tags only).

## Open: beginner-red-hold precondition (23 Nov, after review round 1)
Re-running `maestro/beginner-red-hold.yaml` after appending the two crash assertions failed at step 1, `assertVisible: "Not connected"`
on Profile (Health Connect state on AutoFit_Fresh is not "Not connected"). The failure is before the appended lines and is a
device-state precondition, not a flow edit. The flow is tagged `spec`, not `smoke`, so `regression -Quick` does not run it. Not fixed:
Health Connect state on the emulator is the owner's. Owner action: set Health Connect to not connected on AutoFit_Fresh, or tell me
to drop the precondition from the flow, then re-run this flow.

## Review round 2 (spec-reviewer, HEAD d17ee52): CLEAN
Round 1 #1, #2, #3, #5 confirmed fixed. #4 (rotation) judged resolved enough not to block: the spec forbids app changes, R01 allows
"kept or clearly reset", the deviation is documented with option A recommended and option B (follow-up spec) named. The
`beginner-red-hold` Health Connect precondition is a device-state item, not a flow defect. Owner confirms rotation option A at merge.
