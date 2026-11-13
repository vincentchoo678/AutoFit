# history-pick-polish spec ("Build from your history" screen, looks only)

**No logic change, no schema change, no AI change, no new dependency.** CLAUDE.md applies in full. File: `HistoryRoutinePickScreen.kt`
(plus shared components only if a parameter is needed, with defaults unchanged).

## Problems (owner screenshot, dark mode)
Checkboxes touch the text; rows are cramped; the order badge is not visible until ticking; a duplicate "Routine" title above the real
title; the lower half of the screen is empty.

## Changes
1. **Header:** use the header style of the other pushed screens: back arrow + "Build from your history" as the one title, the explanation
   under it ("Pick the workouts to turn into days, in the order you train them."). Remove the separate "Routine" title.
2. **Rows become cards:** each workout name is a full-width selectable card in the existing `ChoiceCard` / `AppCard` style, 16 dp inner
   padding, 8 dp between cards, the whole card tappable (no separate checkbox).
   - Left: the name (titleMedium) and "14 times · last 9 Nov" under it (labelMedium, secondary text colour).
   - Right: ticked -> a 28 dp round badge with the order number (1, 2, 3...) in `Done` / `OnDone`; not ticked -> an empty outlined
     circle (Divider colour). A ticked card also gets a 1.5 dp `Done` outline.
   - At 6 ticked, unticked cards look disabled (reduced alpha) and do nothing on tap, as now.
3. **Hint under the list** (labelMedium): "Days follow the order you tick. You can rename and reorder them in the editor next."
4. **Pinned button** (unchanged position): "Pick at least 2 workouts" (disabled) for 0-1 ticks, otherwise "Build routine (<n> days)".
5. Light and dark mode both checked; TalkBack: each card reads "<name>, <n> times, last <date>, selected, day <k>" / "not selected".

## Tests
Update the existing SmokeTest for the new button text ("Pick at least 2 workouts" at 0 and 1) and the badges (1 and 2 after two taps on
the cards). Add one assertion that "Routine" is not shown as a second title.

## Verification and report
`assembleDebug`, `testDebugUnitTest`, `assembleDebugAndroidTest`; instrumented via `adb install -r` + `am instrument` (NEVER a Gradle
`connected*` task). Add a short "Pick screen polish" section to `docs/reports/history-routine-report.md`. Do not commit.

## Owner emulator checklist
1. New routine -> From my history: cards with spacing, one title, the hint, the button says "Pick at least 2 workouts".
2. Tap Upper then Lower: badges 1 and 2 with green outlines; button "Build routine (2 days)".
3. Untap Upper: Lower becomes 1. Light and dark mode both look right.
