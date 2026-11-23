# roborazzi-screenshots (ch5 note)
- Built: JVM visual regression tests with Roborazzi 1.79.0 + Robolectric 4.18.1. 17 key screens x light/dark = 34 recorded PNGs in
  `app/src/test/screenshots/`, from fake state only (no database, network or AI).
- `testDebugUnitTest` compares every image (`roborazzi.test.verify=true`) and fails on a visual change; `recordRoborazziDebug` re-records.
- Tests: 1566 JVM unit tests pass (+34 screenshot tests), stable over two full re-runs (all 34 comparisons "unchanged").
- No production code change: Workout and Routine editor use the real ViewModels with the JVM fakes.
- Images for the report: app/src/test/screenshots/today_green_dark.png, workout_based_on_light.png, readiness_beginner_hold_light.png
