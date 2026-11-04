# Gestures follow-up report

## Changes
- **Part A (reorder)** `presentation/common/ReorderableList.kt` rewritten as `HoldToReorderHost` + `HoldReorderState` + `Modifier.reorderHeader(state, index)`. The old `ReorderableList` composable is deleted (unused).
  - One pointer handler on the host node (Initial pass, never consumes the down). It only starts if the touch lands inside a registered header, then waits for the long-press; moving (scroll/swipe) before the timeout cancels it.
  - On pick-up: `HapticFeedbackType.LongPress`, a compact overlay (fade-in) covers the content: one 48 dp row per item (drag handle, name, "N sets"), the held row is elevated, scaled 1.03 and follows the finger, displaced rows animate to their new slot (`dragTargetIndex`).
  - `onMove(from, to)` is called ONCE on release; then `onDropped(to)`. Cancellation (gesture stolen, composable left) resets state in `finally` and moves nothing.
  - The overlay covers the content instead of replacing it, so the node owning the gesture stays composed and the drag is never cancelled by the collapse.
  - Workout screen: "Reorder" menu item, reorder mode, Done button and its `BackHandler` removed. **Add Exercises** and **Cancel Workout** (still confirm + Discard path) are ordinary buttons at the end of the list. After a drop the list does `animateScrollToItem(to)`. Reorder is disabled while any exercise is swapping.
  - Editor: "Reorder" item, reorder mode and Done removed; same host wraps the list; swipe-to-delete + Undo unchanged.
  - Back on the workout screen: only the Discard dialog handler remains (plus the picker's own).
- **Part B** `finishOutcome(doneSets, totalSets)` (`FinishOutcome.DiscardEmpty / ConfirmUnticked(count) / FinishNow`) in `WorkoutHelpers.kt`. ViewModel state `showEmptyFinishConfirm` (survives rotation like `untickedConfirmCount`). Dialog "No sets logged" with **Discard workout** (existing discard path, single pop) and **Keep training**. The other two Finish cases are unchanged.
- **Part C** `FinishOutcomeTest` (6: 0/5, 0/0, 2/5, 5/5, 1/5 boundary, 1/1). Helper tests untouched.

## Verify (real, filtered output)
- `assembleDebug`: BUILD SUCCESSFUL (no `e:` lines)
- `testDebugUnitTest`: BUILD SUCCESSFUL (FinishOutcomeTest 6/0 failures, WorkoutGesturesTest 28/0 failures)

## Choices beyond the spec
- Collapse is a fade-in of the compact overlay rather than a per-card shape animation; the exit is instant on release so the expanded list is back immediately.
- Held row is centred on the finger (not grab-offset preserving).
- The editor does not auto-scroll after a drop (its list has other items above the cards); the workout screen does.
- Compact rows are fixed at 48 dp + 4 dp gap so ~12 exercises fit; the overlay is not scrollable.
- Unused imports (`detectTapGestures`, `pointerInput`) may remain in the two screens; harmless.

## NOT verified (needs the emulator; I did not run the app)
- Everything on the emulator checklist (items 1-6).
- That the Initial-pass `awaitFirstDown` + Main-pass `awaitLongPressOrCancellation` combination really leaves scrolling, text fields and set-row swipes untouched, and that the editor card swipe does not conflict with the header long-press (expected fine: horizontal movement cancels the long-press, but unchecked).
- Header hit-testing via `boundsInRoot` (registered/removed as lazy items scroll in and out, and after a reorder changes indices).
- Drag feel: row sliding, lift, haptic, and `animateScrollToItem` after the drop.
- Rest timer staying with its exercise after a drag (logic reused and unit-tested, runtime unchecked).
- Single pop after "Discard workout" from the new dialog.
