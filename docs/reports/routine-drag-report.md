# Report: routine-drag (13 Nov 2026)

No schema change, no AI change, no new dependency. Not committed.

## Changes
- **`domain/routine/RoutineFolders.kt`**: pure `dropAction(routineFolderId, targetFolderId)` -> `DropAction.Move(target)` / `NoOp` (same folder, or no folder onto no folder, is a no-op).
- **`RoutineViewModel`**: `dropRoutine(routineId, targetFolderId): Boolean` (true only for a real move; sets `lastMove`), `undoMove()` (moves it back to the folder it came from), and `lastMove` clears itself after `REMOVE_UNDO_MS` (5 s), like the workout screen's "Removed <exercise>".
- **`RoutineSelectionScreen`**: `onDropRoutine` action and a snackbar "Moved <name> to <folder or My routines>" with **Undo**.
- **`RoutineFoldersSection`**: each routine card is a drag source (long press; the drag data is the routine id only, `flags = 0` so it stays inside the app; the preview is a snapshot of the card; the dragged card gets a lifted shadow). Every folder block (header AND cards; a collapsed folder is just its header) and the "My routines" block are drop targets: while a card hovers and dropping would really move it, the block gets a `Done` outline (2 dp) and its header reads "Drop to move here". A successful drop gives a short haptic tick. "My routines" stays composed (zero height, no spacing) when empty and stays visible while a drag is in progress, so a routine can always be dragged out of a folder. Tap, the card "..." menu and "Move to folder..." are unchanged.
- **New `RoutineDragSource.kt`**: a small drag-source modifier node (see below).
- Delete-folder dialog: "Its 1 routine moves to My routines." for one routine (spec text kept for other counts).

## Two bugs found by driving the real drag on the emulator
1. **The stock `Modifier.dragAndDropSource` never started a drag on a card.** It starts on a long press detected with `detectTapGestures`, which ignores a press that a child already consumed, and a routine card has its own click handler (tap = open). With the stock modifier the long press was ignored and the gesture scrolled the list. Proven by an experiment (card made non-clickable: the drag started and the drop worked). Fix: `routineDragSource`, a node that reuses the public `DragAndDropSourceModifierNode` but detects the long press with `awaitFirstDown(requireUnconsumed = false)` + `awaitLongPressOrCancellation`. It never consumes anything, so taps and scrolling are unaffected. The stock detector is internal in foundation 1.10, so there is no parameter to change it.
2. **The hover highlight never showed.** Android only delivers the drag's clip data with the final drop, so my `onEntered` check could not read the routine id. The check now uses the section's own state (set when the card is picked up).

## Tests and verification (real output, filtered)
- `assembleDebug`, `testDebugUnitTest`, `assembleDebugAndroidTest`: BUILD SUCCESSFUL.
- Unit tests: 1,120 (1,107 before), 0 failures, 0 errors, 0 skipped. New: 5 `dropAction` cases (`RoutineFoldersTest`) and 8 ViewModel tests (`RoutineDropViewModelTest`): drop moves and offers Undo, Undo restores the previous folder (folder A -> B -> back to A, folder -> My routines -> back), own folder / unfiled onto My routines / unknown id do nothing and show no snackbar, the Undo offer ends after `REMOVE_UNDO_MS`, a second drop replaces the offer and the first timer does not clear it.
- Instrumented on emulator-5554 (`adb install -r` + `am instrument`, no `connected*`): OK (112 tests, unchanged count).
- **Compose test drag: not possible.** I tried one `performTouchInput` long-press drag SmokeTest; it cannot start a system drag-and-drop (that needs real pointer input through the window manager), the folder count stayed 0, so I removed it instead of leaving a failing or empty test.
- **Emulator, real drags with `adb shell input motionevent`** (DOWN, hold 1.3 s, moves, UP) on the owner's data, using a TEMPORARY folder "zzdragtest" that I created and deleted again:
  - card from "My routines" onto an expanded folder: drop works, "zzdragtest (1)", "My routines (14)", snackbar "Moved Upper / Lower (from history) to zzdragtest" + Undo;
  - while hovering: green `Done` outline around the target block, header "Drop to move here", preview follows the finger (screenshot);
  - card out of the folder onto "My routines": works, "My routines (15)", snackbar "... to My routines";
  - **Undo**: tapped within the window, counts went back (folder 0, My routines 15);
  - drop onto a **collapsed** folder's header: works (1 / 14), the folder stays collapsed;
  - a drop on the card's own block (and a hold at the bottom edge): counts unchanged, no snackbar;
  - tap on a card still opens that routine ("Back to routines" appears) and the card "..." menu still opens with "Move to folder...";
  - cleanup: deleted "zzdragtest" via its menu; the routine it held went back to "My routines (15)"; no folder remains. The owner's routines and history were not changed (the same 15 routines, the same active one). The "My routines" block is expanded, as I found it.

## Auto-scroll
Compose drag and drop (and Android's drag framework) does **not** scroll the list near the screen edges: the list did not move while the preview was held at the bottom edge. As the spec says, collapsed folder headers are the fallback; collapsing folders keeps every target on screen. Not implemented here.

## Choices beyond / different from the spec
- Highlight and "Drop to move here" only appear when a drop WOULD move the routine; hovering its own folder shows nothing (so it does not promise a move).
- The drag preview is a snapshot of the card (the stock default look) via a custom node, not a plain shape.
- `lastMove` shows only one Undo at a time (a second drop replaces it); Undo undoes the last move only.
- The old `dragging` flag is the dragged routine id: it is cleared by any target's `onEnded`.

## Not verified
- Light theme, rotation during a drag, and a drag from a very long list that needs scrolling mid-drag (no auto-scroll).
- The haptic tick (cannot be observed from here).
- Owner checklist item 5 beyond what I tapped (tap, "..." menu) is covered above; the rest of the checklist was exercised by me on the emulator as listed.
