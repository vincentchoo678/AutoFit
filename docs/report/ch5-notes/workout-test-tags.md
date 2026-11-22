# workout-test-tags (Ch5 note)

- Built: a central `TestTags` object and `testTag` ids on the workout, today, check-in, readiness, nav, profile and settings screens, with `testTagsAsResourceId` at the root and inside bottom sheets.
- Why: Maestro flows were using text and point taps, which break when copy or layout changes. Ids are stable.
- Tests: 1510 unit tests pass (TestTagsTest checks string values and uniqueness); `TestTagsSmokeTest` (androidTest) passed.
- Maestro: `maestro/why-this-weight.yaml` and `maestro/beginner-red-hold.yaml`, no point taps; regression -Quick PASS (2 flows) on AutoFit_Fresh.
- Deviations: no number-keypad tags (system keyboard cannot be tagged), no `nav_progress` tab.
- Screenshots: `docs/reports/screens/` (flow `takeScreenshot` outputs).
- Open: untrack stray `app/src/main/assets/exercise_guides.json` before merging.
