# readiness-screen-refresh report

## Changes
- `ReadinessScreen.kt`: `onOpenProfile` removed from `ReadinessScreen`/`ReadinessContent`, replaced by `onBack`. New layout:
  `BackTopAppBar("Readiness")`, then the scrolling column: `DemoBanner`, the date as a small caption (`labelMedium`), Health Connect card
  (if shown, unchanged), state card, deload card, Based on, button, Health Connect status line, Recent readiness, debug tools.
  `ScreenHeader` and the "Profile" action are gone. `StateCard` now shows `prescriptionHeadline(level, consecutiveReds)` as its second line
  (the same text Today shows). `StatsRow` and `PrescriptionCard` are deleted. "Based on" is untouched (simplified wording still has no "RIR").
- `ReadinessPresentation.kt`: pure `readinessHistoryEmptyText(demoActive, hasRows)` and `DEMO_READINESS_HISTORY_TEXT`.
  `RecentReadinessSection` uses `LocalDemoLabel.current != null` (the same flag `DemoBanner` reads; no new source of truth).
- `AutoFitNavHost.kt` READINESS route: `onBack = { navController.popBackStack() }` (system back already pops the stack, so both do the same).
- `TodayScreen.kt` `ReadinessSection`: the whole readiness `FlagCard` is clickable (clipped to `CardShape`, `Role.Button`) with merged TalkBack
  text "<headline>, <prescription>. Opens readiness details."; "Details" renamed "See details". "Connect heart rate" is a separate click target
  and still works on its own.
- `androidTest/.../SmokeTest.kt`: only the pre-approved signature edit (`onOpenProfile = {}` -> `onBack = {}`); both assertions untouched.
- New `ReadinessEmptyTextTest` (3 tests).

## Verify (real output)
`.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest`: `BUILD SUCCESSFUL`; unit tests: 1238 total, 0 failed (summed from the
result XML files). The androidTest sources compile (so the SmokeTest edit is valid) but were NOT run: no `connected*`, nothing installed.
No JVM test referenced `StatsRow`/`PrescriptionCard`, so nothing needed discussion.

## Choices beyond the spec
- The removed `StatsRow` carried the numeric stat blocks; the numbers are still shown in "Based on", as the spec intended.
- "See details" stays a visible text action even though the whole card is now clickable (clear target, and it keeps a separate TalkBack action).
- No extra `BackHandler` was added: the nav host's default back already pops the Readiness route.
- Hand-fixed nesting: `ReadinessContent` now wraps the scroll column in an outer `Column` for the top bar (indentation of the inner block left as is
  to keep the diff small).

## Not verified
- Any on-device behaviour: the owner checklist (spec section 4, emulators 5554 look-only / 5556), dark and light themes, font scale 1.3, and
  that the card tap and the "Connect heart rate" tap do not interfere.
- Gradle noted "app/build.gradle.kts has changed" when starting; I did not edit that file in this task.
- Nothing is committed.
