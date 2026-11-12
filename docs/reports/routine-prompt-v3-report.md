# routine-prompt-v3 report

## Changes
1. `AutoFitConstants.kt`: `HYPERTROPHY_ISOLATION_REPS_B_HIGH` 20 -> 18, `BODYWEIGHT_EASY_REPS_A_HIGH` 15 -> 14,
   `BODYWEIGHT_EASY_REPS_B_HIGH` 20 -> 18. Hard limits unchanged.
2. `RoutinePrompt.kt`: `ROUTINE_PROMPT_VERSION = 3` (no wording change; text comes from the constants).
   `docs/training-principles.md`: v0.5 header + changelog line, hypertrophy isolation "10-15 or 12-18", bodyweight "8-14 or 12-18".
3. `CloudAiRepositoryImpl.kt`: new last constructor param `log` (default: `Log.w("ClaudeAiClient", it)` only when `BuildConfig.DEBUG`).
   When a structure failure is followed by a repair call it logs `DEBUG repair: <note>` (the existing `repairNote(issues)` text only).
4. Tests: new `SoftTargetsConsistencyTest` (15 soft pairs incl. the 3 changed ones and `BUILDER_*`); `RoutinePromptTest`
   `version_isTwo` -> `version_isThree` plus a text test ("12-18", "8-14" present; "8-15", "12-20" absent);
   `CloudAiRepositoryRepairTest.repairPath_logsTheNoteOnce_andAFirstTrySuccessLogsNothing`.

## Other soft pairs vs the hard limits
None violate them. All hypertrophy, strength, general, bodyweight-hard and `BUILDER_*` pairs have width 3-6 and lie within 3..30,
so nothing is listed for the owner and nothing else was changed.

## Verify (real output)
- `.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest`: BUILD SUCCESSFUL; unit tests 1033 (was 1030), 0 failures, 0 skipped.
- Both APKs installed with `adb install -r`; `adb shell am instrument -w com.autofit.test/androidx.test.runner.AndroidJUnitRunner`: `OK (92 tests)`.
  No Gradle `connected*` task used.

## Choices beyond the spec
- The repair log fires only when a repair call will actually follow (not on the final failed attempt), so "one log line = one repair call".
- `RoutinePromptReportTest` was not changed. It writes its artifacts during `testDebugUnitTest`; I did not open or diff the regenerated
  `docs/reports/routine-prompt-report.md` / `current-routine-prompt.md`.

## Not verified / incident
- Owner checklist (5 live generations, count of `DEBUG http=200` per tap, the `DEBUG repair:` lines): needs the live API and your profiles.
- During the first instrumented run the emulator's system server crashed ("INSTRUMENTATION_ABORTED: System has crashed"; activity manager null).
  It recovered on its own without a reboot or wipe, the app stayed installed, and the re-run passed. Treat that first run as an emulator fault,
  not a test result.
- The earlier `connectedDebugAndroidTest` run (before CLAUDE.md banned it) may have wiped the emulator's AutoFit data.
