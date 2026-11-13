# nav-regenerate-fix report

## Changes
`presentation/navigation/AutoFitNavHost.kt` only:
- New local helper `navigateToRoutineTabAndRegenerate()` next to `navigateToTab`: navigates to `routineSelection(autoRegenerate = true)` with
  `popUpTo(TODAY) { saveState = true }`, `launchSingleTop = true`, `restoreState = false` (WHY comment in code).
- `PROFILE` destination `onSaved`: order kept (pop the editor when editing, or go to Today on first launch), then the plain
  `navController.navigate(routineSelection(true))` is replaced by the helper. Both paths use it.
- `navigateToTab`, the `KEY_AUTO_REGENERATE_CONSUMED` logic and all other destinations are untouched.

## Verify (real output)
- `.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest`: BUILD SUCCESSFUL; unit tests 1033, 0 failures, 0 skipped.
- `adb install -r` both APKs, then `am instrument`: `OK (92 tests)`. No Gradle `connected*` task.

## Choices beyond the spec
- No navigation test added: no existing androidTest hosts the `NavHost` (`SmokeTest` composes screens statelessly); a NavHost test would need
  the full `AutoFitApplication` wiring and a profile in Room, so it is not cheap.

## Not verified
- The behaviour itself (owner checklist 1-5) was not exercised: it needs "Regenerate now", which calls the billed Claude API and
  changes the owner's routine, so I did not trigger it. The fix follows the spec's recipe; the existing tests only confirm nothing else broke.
- One thing to watch on the emulator: `restoreState = false` leaves any previously saved Routine-tab state unused; tapping the Routine tab
  later uses `navigateToTab` (restoreState = true), so check checklist item 2 (Profile then Routine) specifically.
