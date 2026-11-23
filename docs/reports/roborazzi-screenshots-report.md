# roborazzi-screenshots report

stacked on: spec/done-as-planned

Spec: `docs/roborazzi-screenshots-spec.md`. Run by autopilot 23 Nov (overnight rules). No UI change: no Maestro (`-NoDevice`).

## Plan
1. Gradle (test-only): Roborazzi 1.79.0 plugin (root `apply false`, app applies it), `roborazzi`, `roborazzi-compose`,
   `roborazzi-junit-rule`, Robolectric 4.18.1, `ui-test-junit4` for the `test` source set (the existing debug `ui-test-manifest` is enough);
   `unitTests.isIncludeAndroidResources = true`; `roborazzi { outputDir = src/test/screenshots }`; `roborazzi.test.verify=true` in
   gradle.properties so `testDebugUnitTest` compares; `recordRoborazziDebug` re-records.
2. One shared helper (`screenshots/ScreenshotRule` style): `@Config(qualifiers = "w411dp-h891dp-xxhdpi")`, `@GraphicsMode(NATIVE)`,
   light and `+night`, en-US, animations off, fixed dates passed in as parameters (the content composables take `zone`/`today`).
3. Screens from stateless `*Content` composables with fake UI state: Today (Green / Yellow / Red / deload / no data), Readiness (Green,
   Red with check-in reason, beginner hold), Summary, History list, Progress chart, Settings. Workout (reason line, expanded "Based on",
   beginner) and Routine editor only take a ViewModel: build the REAL ViewModel with the existing JVM fakes (`testing/Fakes.kt`), so no
   production split is needed (if one is, it is listed below).
4. Record, then run `testDebugUnitTest` twice to show stable comparisons.
5. Docs: `docs/test-plan.md` visual regression section.

Risks: Roborazzi is built against AGP 8.13 (AGP here 9.3.3); Robolectric SDK support for targetSdk 36 / compileSdk 37 (fallback
`@Config(sdk = [35])`); `isIncludeAndroidResources` applies to all unit tests (check the whole suite stays green and not much slower).

## Changes
- `build.gradle.kts`: Roborazzi plugin 1.79.0 `apply false`. `app/build.gradle.kts`: applies it; `roborazzi { outputDir = src/test/screenshots }`;
  `testOptions.unitTests { isIncludeAndroidResources = true; robolectric.pixelCopyRenderMode = hardware }`; test deps Compose BOM +
  `ui-test-junit4`, Robolectric 4.18.1, `roborazzi`, `roborazzi-compose`, `roborazzi-junit-rule` 1.79.0.
- `gradle.properties`: `roborazzi.test.verify=true` (testDebugUnitTest compares).
- `app/src/test/java/com/autofit/screenshots/`: `ScreenshotTest` (base: parameterized light / `+night`, `snap`, `render`, `capture`),
  `ScreenshotFixtures` (fixed date 4 Nov 2026, UTC, readiness assessments), and Today (5), Readiness (3), Workout (3), History
  (summary, history list, progress chart), Routine editor (1), Settings (1), Profile "How the AI is used" (1) tests.
- `app/src/test/screenshots/`: 34 PNGs (17 screens x light/dark).
- `docs/test-plan.md`: visual regression row and section (how to re-record).

No production code change: no screen had to be split. Workout and Routine editor use the real ViewModels with the JVM fakes.

## Gate output
1. Build + unit, run twice with `--rerun-tasks` (stability, spec §3):
```
run 1: rc=0 179s unit total 1566 failures 0 screenshot tests 34
run 2: rc=0 149s unit total 1566 failures 0 screenshot tests 34
```
   Baseline 1532, +34. Roborazzi results (`app/build/test-results/roborazzi/debug/results/*.json`): `{'unchanged': 34}`, so the
   verify comparison ran for every image.
2. androidTest: not applicable (spec §4, JVM only). 3. Maestro: not applicable (no UI change; `-NoDevice`). 4. Regression smoke:
   not run (no UI change; the autopilot's tiered rule runs no Maestro for it).
5. Docs: `docs/test-plan.md` updated.

## Choices beyond the spec
- Locale qualifier `en-rUS` added to the spec's `w411dp-h891dp-xxhdpi` (the spec asks for en-US).
- Workout images capture the exercise card node, not the whole screen: the header's elapsed-time clock reads the real time.
- Plus one screen not in the list: Profile "How the AI is used" (static; used to prove the toolchain first).
- Fixed readiness values come from the existing previews' samples, so the images match what the previews show.

## Observations for ui-ux-review
- The expanded Workout callout reads "Up 3.1% from 80.0 kg" over "Up 2.5%: you're recovered ..." (the barbell snap to 82.5 kg); the
  two percentages can confuse (`workout_based_on_light.png`).

## Review
spec-reviewer (sonnet, default: not high-risk): **CLEAN**, 4 notes. (1) PNGs recorded on this Windows machine; another OS or CI may
differ in anti-aliasing: follow-up, add a small `changeThreshold` or re-record there if CI is added. (2) Unit test options apply to all
unit tests; no other Robolectric tests exist, the full suite stays green. (3) 17 screens incl. one extra ("How the AI is used"),
documented. (4) Plan listed `ui-test-manifest`; corrected.

## Could not verify
- That a changed image fails the test was not demonstrated by mutating a reference (the runner denied the temporary file swap). Evidence
  that verify is on: 34 "unchanged" comparison results, and Roborazzi's documented verify behaviour.

KMP rules: no production change; test code only.

## Write-up
Design-changes: none (test tooling only). Ch 5 testing: visual regression, 34 screenshot tests; Ch 4 4.6 can use the PNGs.
