# routine-drag spec (drag a routine card into a folder)

Follow-up to `routine-folders-spec.md`. **No schema change, no AI change, no new dependency** (Compose foundation's drag-and-drop API is
already in the BOM). CLAUDE.md applies in full.

## Behaviour
- **Long-press** a routine card (in any folder or in "My routines") to pick it up: the card shows a lifted shadow and a drag preview follows
  the finger (`Modifier.dragAndDropSource`, the drag data carries the routine id only, inside the app).
- **Drop targets** (`Modifier.dragAndDropTarget`): every folder block (header AND its card area, also when collapsed: the header alone is
  the target) and the "My routines" block. While a card hovers over a target, that target gets a highlighted outline (`Done` colour, 2 dp)
  and its header text reads "Drop to move here".
- Dropping on a different folder calls the existing `moveRoutine(routineId, folderId)`; on "My routines", `folderId = null`. Dropping on
  its own folder, or outside any target, does nothing. A short haptic tick on a successful drop, and a snackbar "Moved <name> to <folder>"
  with **Undo** (moves it back), using `REMOVE_UNDO_MS` like the workout screen.
- While dragging, "My routines" stays visible even when empty (so a routine can always be dragged out of a folder).
- A tap still opens the routine and the card "..." menu still works; "Move to folder..." stays as the accessible alternative.
- Order inside a folder is unchanged (no reordering in this spec).
- Auto-scroll: if the platform drag does not scroll the list near the edges, say so in the report; collapsed folder headers are the
  fallback targets, so collapsing folders keeps every target on screen.

## Tests
- JVM: the drop decision is a pure function `dropAction(routineFolderId, targetFolderId)` -> `Move(target)` / `NoOp` (same folder,
  null to null), tested; Undo restores the previous folder (ViewModel test with fakes).
- Instrumented: if the Compose test API can perform a drag-and-drop on the production screen, add one SmokeTest (drag a card from
  "My routines" onto a folder header -> the folder count goes up by one); if not, say so in the report and rely on the owner checklist.

## Verification and report
`assembleDebug`, `testDebugUnitTest`, `assembleDebugAndroidTest`; instrumented via `adb install -r` + `am instrument` (NEVER a Gradle
`connected*` task). Report `docs/reports/routine-drag-report.md`. Do not commit.

## Owner emulator checklist
1. Long-press a card in "My routines", drag it onto a folder: the folder outline highlights, the card moves, count updates, snackbar shows.
2. Undo: it goes back.
3. Drag a card out of a folder onto "My routines": it moves back.
4. Drag onto a collapsed folder's header: it moves in (folder stays collapsed, count +1).
5. Tap and the "..." menu still work as before.
