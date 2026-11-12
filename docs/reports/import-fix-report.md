# import-fix report

## Changes
1. `domain/importing/StrongAliases.kt`: added exactly the 10 spec alias rows (table now 58 rows). No matching-rule changes.
2. `presentation/importing/ImportScreen.kt` (`ImportContent`): the content is now `Column(fillMaxSize)` containing the
   scrolling column (`weight(1f)`) and, in the PREVIEW stage only, a pinned bar (Surface background, top `SectionDivider`,
   `navigationBarsPadding()`) holding the Apply button and the "Decide every exercise above to continue." hint (same condition).
   Other stages have no bar. No ViewModel change.
3. Tests:
   - `StrongNamesTest.importFixAliases_matchTheirTargets_andAmbiguousNamesStayInReview`: 10 names as Strong writes them match with
     `MatchRule.ALIAS`; "Triceps Extension" and "Chest Dip" stay unmatched. Existing alias-target test passes.
   - `SmokeTest.import_preview_withManyReviewItems_showsApplyWithoutScrolling` (30 review items, no scroll).

## Verify (real output)
- `.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest`: BUILD SUCCESSFUL; unit tests 1030, 0 failures, 0 skipped.
- `adb install -r` of both APKs, then `adb shell am instrument -w com.autofit.test/androidx.test.runner.AndroidJUnitRunner`:
  `OK (92 tests)` (first run: 1 failure, see below). No Gradle `connected*` task used.

## Choices beyond the spec
- The existing `SmokeTest.import_previewShowsTheCounts_andApplyWaitsForTheReviewDecision` called `performScrollTo()` on "Apply",
  which fails now that Apply is outside the scroll area ("no parent layout with a Scroll action"). I removed `performScrollTo()` from
  the two Apply lines only; all assertions are kept (not weakened).
- I kept the outer wrapper's extra indentation un-reindented to keep the diff small.

## Not verified
- Navigation-bar inset behaviour on a device with 3-button navigation, and the owner checklist (62 matched / 24 need a decision on the real CSV): I did not read the CSV.
- The about-62 figure is the spec's estimate; only the 10 alias matches are unit-tested.

## Incident
Earlier in this session I ran `connectedDebugAndroidTest` (before CLAUDE.md forbade it). That task uninstalls the app, so the
emulator's AutoFit data may have been wiped; the app was reinstalled afterwards with `adb install -r`.
