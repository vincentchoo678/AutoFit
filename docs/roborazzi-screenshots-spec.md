# Spec: roborazzi-screenshots (JVM screenshot tests of key screens, light and dark)

Queue row: 6. Owner decision: tooling plan T5. `/ship-spec docs/roborazzi-screenshots-spec.md`.
Report: `docs/reports/roborazzi-screenshots-report.md`. Schema change: no. AI change: no. plan-review: no.

## 0. Ground rules
CLAUDE.md applies. Test-only change (Gradle test dependencies, test sources, one Gradle task config). No production code change,
except making a screen's content composable callable with fake state if it isn't yet (stateless content function split out of a
ViewModel-bound screen); list each such split in the report. Use Context7 for the current Roborazzi + Robolectric setup with AGP 9.

## 1. Why
Maestro checks behaviour on a device; it can't tell if a colour, spacing or dark-mode contrast changed. Roborazzi renders Compose
screens on the JVM (Robolectric), saves PNGs and compares them with the recorded ones, so visual regressions fail a unit test.
The recorded PNGs are also clean, repeatable screenshots for the report.

## 2. Rule
- Add Roborazzi + Robolectric + compose ui-test to the `test` source set; `@Config(qualifiers = "w411dp-h891dp-xxhdpi")`,
  light and dark (`+night`) for each screen.
- Screens with fake state (no database, no network): Today (Green / Yellow / Red / deload / no data), Readiness (Green, Red with
  check-in reason, beginner hold), Workout (one weighted exercise with reason line; expanded "Based on"; beginner mode), Summary,
  History list, Progress chart, Routine editor, Settings. ~20 images × 2 themes.
- Recorded images in `app/src/test/screenshots/` (committed). `testDebugUnitTest` runs the comparison
  (`roborazzi.test.verify=true` in gradle.properties or the task config); `./gradlew recordRoborazziDebug` re-records.
- A failing comparison writes the diff image to `app/build/outputs/roborazzi/`; `scripts/regression.ps1` already reports unit
  failures, so no script change.

## 3. Expected numbers
All screenshot tests pass on a second run (stable rendering: fixed clock, fixed locale en-MY? use en-US, no animations).

## 4. End-to-end test
Not applicable (JVM only).

## 5. Owner checklist
Morning: open `app/src/test/screenshots/` and look at the dark-mode Today and Workout images.

## 5b. Screens that show this behaviour
The screens listed in 2.

## 5c. Must NOT show
Real user data (fake state only); network or AI calls.

## 6. Docs
`docs/test-plan.md` (visual regression section; how to re-record).

## 7. Report impact
Ch 5 testing: visual regression tests (count); Ch 4 4.6 UI can use the recorded images as clean screenshots.
