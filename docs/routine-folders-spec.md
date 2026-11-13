# routine-folders spec (Strong-style folders on the Routine tab)

**Schema change: v12 -> v13** (one new table, one new nullable column). No AI change, no new dependency. CLAUDE.md applies in full.
Run AFTER `routine-tweaks` and `history-routine` (same screen). Reference: the owner's Strong screenshots (folder header with icon,
"Name (n)", a "..." menu with Collapse / Add / Rename / Delete; a two-column card grid; collapsed folders as single lines).

## 1. Data (migration 12 -> 13)
```sql
CREATE TABLE IF NOT EXISTS `routine_folders` (
  `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  `name` TEXT NOT NULL,
  `position` INTEGER NOT NULL,
  `collapsed` INTEGER NOT NULL DEFAULT 0,
  `createdAtMillis` INTEGER NOT NULL)
ALTER TABLE `saved_routines` ADD COLUMN `folderId` INTEGER
```
- `folderId` is nullable with NO foreign key (same reasoning as `workout_logs.routineId`): deleting a folder sets its routines' `folderId`
  to NULL in one transaction; routines are never deleted with a folder. Existing routines start in no folder.
- Add `MIGRATION_12_13` to `MIGRATIONS`, export `13.json`, extend `MigrationTest` (contiguity, full chain, a 12 -> 13 test that keeps every
  routine and its `isActive`).
- Domain: `RoutineFolder(id, name, position, collapsed)`; `SavedRoutine.folderId: Long?`. Repository (port in domain, impl in data):
  `observeFolders()`, `createFolder(name)`, `renameFolder(id, name)`, `deleteFolder(id)` (@Transaction: unfile, then delete),
  `setFolderCollapsed(id, collapsed)`, `moveRoutine(routineId, folderId: Long?)`.
- Pure `validateFolderName(name, existing)`: trimmed, 1..40 characters (`FOLDER_NAME_MAX` in constants), unique case-insensitively.

## 2. Routine tab layout (replaces "Other routines (n)" from ui-polish-2)
Top part unchanged: active routine header, day grid, "Start an empty workout", "+ New routine" (from routine-tweaks). Below it:
- Section header **"Your routines"** with a small folder-plus icon button (content description "New folder") -> name dialog.
- One block per folder, in `position` order:
  - Header row: folder icon, **"<name> (<n>)"**, and a "..." button. Tapping the header toggles collapse (stored in the table, so it
    survives restarts). Menu: **Collapse folder / Expand folder**, **Add routine** (opens a picker of routines not in this folder; picking
    moves it here), **Rename**, **Delete** (dialog "Delete <name>? Its <n> routines move to My routines." Delete in Fatigued, Cancel).
  - Expanded: the folder's routines as a **two-column grid of cards**. Card: routine name (2 lines max), "<d> days · AI / Your routine",
    the first exercise names of day 1 (2 lines, ellipsis) and a clock line "Last done <relative date>" or "Not done yet"
    (most recent completed workout with that `routineId`). The active routine shows an "Active" chip. Tap: open that routine's view
    (the existing behaviour of tapping a routine). Card "..." menu: the existing items (Set as active, Edit, Rename, Duplicate, Delete)
    plus **Move to folder...** (list of folders + "No folder").
  - An empty folder shows "No routines yet. Use Add routine." when expanded.
- A final block **"My routines (<n>)"** for routines with no folder, same header style (collapsible, collapse stored in settings because
  it has no table row), same card grid. Hidden when it is empty and at least one folder exists.
- New routines (AI, Build my own, From my history, Duplicate) are created with no folder, except Duplicate, which keeps the original's folder.
- Relative dates: "Today", "Yesterday", "<n> days ago" up to 13 days, then "<d MMM>" (pure function, tested).

## 3. Tests
- JVM: `validateFolderName` (empty, spaces, 41 chars, duplicate in another case); relative-date text; repository fakes for move / delete
  (routines unfiled, never deleted); duplicate keeps the folder.
- Instrumented: `MigrationTest` 12 -> 13; DAO test: delete folder unfiles its routines in one transaction; `SmokeTest`: a folder with 3
  routines shows "<name> (3)" and three cards, collapses to one line on tap, and the menu shows the four items.

## 4. Verification and report
`assembleDebug`, `testDebugUnitTest`, `assembleDebugAndroidTest`; instrumented via `adb install -r` + `am instrument` (NEVER a Gradle
`connected*` task; the migration must run over the owner's existing data). Report `docs/reports/routine-folders-report.md`. Do not commit.

## 5. Owner emulator checklist
1. After install (no uninstall): all 12 routines are still there, under "My routines (12)"; the active one is unchanged.
2. New folder "Upper Lower" -> Add routine -> pick two routines: "Upper Lower (2)" with two cards; "My routines" shows 10.
3. Collapse it, close and reopen the app: still collapsed.
4. Card menu -> Move to folder -> No folder: the routine goes back to My routines.
5. Delete the folder: its routines move to My routines; nothing else is deleted; workout history is unchanged.
