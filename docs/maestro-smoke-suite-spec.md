# Spec: maestro-smoke-suite (core user journeys checked automatically every night)

Queue row: 9 (after workout-test-tags). Owner decision: 22 Nov. `/ship-spec docs/maestro-smoke-suite-spec.md`.
Report: `docs/reports/maestro-smoke-suite-report.md`. Schema change: no. AI change: no. plan-review: no.

## 0. Ground rules
CLAUDE.md §7 in full: AutoFit_Fresh only, never clearState / pm clear / uninstall, routines built manually, never trigger AI
(generation or online swap). App code changes: none, except adding a missing TestTags id (list each in the report). If a journey
can't be automated without an app change, write it as a skipped flow with the reason and move on.

## 1. Why
Only two spec flows exist. A nightly suite of short, independent journey flows catches regressions in the parts of the app no spec
touched, at zero AI cost (run by `scripts/regression.ps1` through the Maestro CLI).

## 2. Rule
- Shared subflows in `maestro/common/` (not run directly; Maestro runs only top-level flows):
  `launch-today.yaml` (launch, wait for Today, discard an unfinished workout if shown), `set-profile.yaml` (env LEVEL:
  new|some|returning|consistent; always "Keep current routine"), `set-demo.yaml` (env SCENARIO: off|green|yellow|red|deload),
  `start-empty-workout.yaml`, `add-exercise.yaml` (env EXERCISE), `log-set.yaml` (env EX, SET, KG, REPS, RIR optional),
  `finish-workout.yaml`.
- Journey flows in `maestro/`, each tagged `[smoke, <area>]`, each starting with `common/launch-today.yaml`, each leaving the app in
  a usable state (demo off, profile Consistent unless the flow is about the profile):
  1 `smoke-today.yaml` Today shows readiness card + Up next or empty state.
  2 `smoke-readiness-matrix.yaml` demo Green/Yellow/Red/deload: Today headline and Readiness screen headline per scenario.
  3 `smoke-workout-log-finish.yaml` start empty, add a machine exercise, log 3 sets, finish, summary shown.
  4 `smoke-history.yaml` the finished session appears in History with its sets.
  5 `smoke-progress.yaml` Progress opens, a chart renders for the exercise, range chips 1M/3M switch.
  6 `smoke-routine-editor.yaml` open the active routine, add an exercise, reorder, remove it again (net no change).
  7 `smoke-swap-offline.yaml` `setAirplaneMode: enabled` → swap an exercise → local candidate list shown → pick one → disable.
  8 `smoke-settings.yaml` dark mode on/off (`setDarkMode`), Show RIR on/off, weight step change and back.
  9 `smoke-checkin.yaml` check-in sheet appears before a workout when not answered; Settings switch to stop asking works and is restored.
  10 `smoke-beginner-no-jargon.yaml` profile Some experience, open a workout: `assertNotVisible` "RIR", "e1RM", "baseline"; restore.
  11 `smoke-rotation.yaml` in a workout with a typed but unticked set, `setOrientation` landscape and back: typed values kept.
  12 `smoke-plates.yaml` barbell exercise → plates sheet opens with a loadable weight.
- Every flow ends with `assertNotVisible: ".*keeps stopping.*"` and `".*isn't responding.*"`, and takes 1–3 screenshots.
- Refactor `beginner-red-hold.yaml` and `why-this-weight.yaml` to use the subflows (tags `[spec, <name>]`); they must still pass.
- `maestro/README.md`: how to run (`maestro test maestro --include-tags smoke`), tags, env, rules.

## 3. Expected numbers
Not applicable (no domain change). The gate is: all smoke flows pass twice in a row on AutoFit_Fresh (second run proves
independence from the first run's leftovers); total runtime of the smoke tag under 15 minutes.

## 4. End-to-end test
The flows are the end-to-end tests. `scripts\regression.ps1 -Quick` must print REGRESSION: PASS with ≥ 12 smoke flows.

## 5. Owner checklist (→ the suite itself)
Owner spot-check in the morning: open `docs/reports/test-runs/maestro-*.html` from the nightly run.

## 5b. Screens that show this behaviour
Today, check-in sheet, Readiness, Workout, Summary, History, Progress, Routine editor, Swap sheet, Settings, Profile, Plates sheet.

## 5c. Must NOT show
Crash/ANR dialogs; "RIR"/"e1RM"/"baseline" in beginner mode; any network/AI loading state during the swap flow.

## 6. Docs
`docs/test-plan.md` (smoke suite table), `maestro/README.md`.

## 7. Report impact
Ch 5: automated UI test suite (12 journeys + spec flows), nightly regression, screenshots; Ch 3 methodology: verification step.
