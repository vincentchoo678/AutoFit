# roborazzi-screenshots report

stacked on: spec/done-as-planned

Spec: `docs/roborazzi-screenshots-spec.md`. Run by autopilot 23 Nov (overnight rules). No UI change: no Maestro (`-NoDevice`).

## Plan
1. Gradle (test-only): Roborazzi 1.79.0 plugin (root `apply false`, app applies it), `roborazzi`, `roborazzi-compose`,
   `roborazzi-junit-rule`, Robolectric 4.18.1, `ui-test-junit4` + `ui-test-manifest` for the `test` source set;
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
