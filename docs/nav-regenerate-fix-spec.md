# nav-regenerate-fix spec

One navigation bug. **No schema change, no AI change, no new dependency.** CLAUDE.md applies in full.

## Bug
Profile tab -> Edit profile -> Save -> "Regenerate now": `AutoFitNavHost` pops the profile editor and then calls
`navController.navigate(AutoFitRoutes.routineSelection(autoRegenerate = true))` with no options. The Routine screen is pushed onto the
PROFILE tab's back stack (Today > Profile hub > Routine selection). The bar highlights Routine, but tapping Profile stays on the Routine
screen, and Back goes to the Profile hub.

## Fix (`presentation/navigation/AutoFitNavHost.kt`, the `PROFILE` destination's `onSaved` only)
When `regenerateRoutine` is true, switch to the Routine TAB the same way `navigateToTab` does, carrying `autoRegenerate = true`:
`popUpTo(AutoFitRoutes.TODAY) { saveState = true }`, `launchSingleTop = true`, and **`restoreState = false`** for this one call (a restored
Routine stack could bring back an old entry without the `autoRegenerate` argument, so it would not start generating). Best option, if it is
small: extract a private helper `navigateToRoutineTabAndRegenerate()` next to `navigateToTab`, with a short WHY comment.
- Keep the existing order: pop the profile editor first (when editing), then switch tabs. The Profile tab keeps its own stack (hub on top).
- The first-launch path (`wasEditing == false`) keeps going to Today; if it also asks to regenerate, it uses the same helper.
- The auto-start-once rule (`KEY_AUTO_REGENERATE_CONSUMED`) must still work: one generation per "Regenerate now", none after rotation or Back.
- Do not change `navigateToTab` or any other destination.

## Tests
Navigation lives in the nav host and is checked on the emulator (as before). Add a Compose/navigation test only if it is cheap with the
existing setup; otherwise say so in the report. Run the usual build, unit tests and instrumented tests (`adb install -r` +
`adb shell am instrument -w com.autofit.test/androidx.test.runner.AndroidJUnitRunner`; NEVER a Gradle `connected*` task).
Report in `docs/reports/nav-regenerate-fix-report.md`. Do not commit.

## Owner emulator checklist
1. Profile tab -> Edit -> change goal -> Save -> "Regenerate now": the Routine tab is selected and generation starts once.
2. While it runs or after it finishes, tap Profile: the Profile hub shows. Tap Routine: the routine screen comes back.
3. On the Routine screen press Back: you go to Today (not the Profile hub).
4. Rotate the emulator during or after generation: it does not generate a second time.
5. "Keep" instead of "Regenerate now" still just returns to the Profile hub.
