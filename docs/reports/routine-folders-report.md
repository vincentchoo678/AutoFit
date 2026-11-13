# Report: routine-folders (13 Nov 2026)

Schema v12 -> v13. No AI change, no new dependency. Not committed.

## Changes
**Data (migration 12 -> 13)**
- `RoutineFolderEntity` (`routine_folders`: id, name, position, `collapsed` default 0, createdAtMillis) and `SavedRoutineEntity.folderId: Long?` (no foreign key). `MIGRATION_12_13` is the two statements from the spec, registered in `MIGRATIONS`; `AppDatabase.version = 13`; `app/schemas/.../13.json` was exported by the build.
- `RoutineFolderDao`: `observeAll` (position, id), `insertAtEnd` (one transaction, position = max + 1), `rename`, `setCollapsed`, and `deleteFolder` (one `@Transaction`: set the folder's routines' `folderId` to NULL first, then delete the folder row). `SavedRoutineDao.setFolder`.

**Domain**
- `RoutineFolder`, `SavedRoutine.folderId` (trailing default null, so every existing constructor call is valid). `RoutineRepository` gains `observeFolders`, `createFolder`, `renameFolder`, `deleteFolder`, `setFolderCollapsed`, `moveRoutine`; its default `duplicate()` now files the copy in the original's folder (new routines from AI / Build my own / history never get a folder).
- New `domain/routine/RoutineFolders.kt`: pure `validateFolderName` (trimmed, 1..40, case-insensitive unique; sealed result + message), `relativeDateText` ("Today", "Yesterday", "<n> days ago" up to 13, then "<d MMM>"), `lastDoneByRoutine`. Constants `FOLDER_NAME_MAX = 40`, `RELATIVE_DAYS_MAX = 13`.
- Settings: `AppSettings.myRoutinesCollapsed` (+ setter, SharedPreferences) because "My routines" has no table row.

**UI** (`RoutineFoldersSection.kt`, edits in `RoutineSelectionScreen.kt`, `RoutineViewModel.kt`)
- "Other routines (n)" is replaced by "Your routines": header with a "New folder" icon button; one block per folder (folder icon, "<name> (<n>)", "..." menu with Collapse/Expand folder, Add routine, Rename, Delete; header tap toggles collapse, stored in the table); expanded = two-column card grid (name 2 lines, "<d> days · AI / Your routine", first day's exercise names over 2 lines, clock line "Last done ..." / "Not done yet", "Active" chip, card menu = existing items + "Move to folder..."); empty folder text; final "My routines (<n>)" block (chevron, collapse in settings; hidden when empty and a folder exists).
- Dialogs / sheets: new / rename folder (name validation messages), delete ("Delete <name>? Its <n> routines move to My routines.", Delete in the Fatigued colour), Add routine picker (routines not already in the folder), Move to folder list (folders + "No folder").
- `RoutineViewModel` takes `SettingsRepository` (all three `Factory` constructions updated) and exposes the folder actions. The empty-state branch (no active routine, routines exist) shows the same section.

## Tests
- JVM `RoutineFoldersTest` (18): folder name rules (empty, spaces, trim, 40 / 41 chars, duplicate in another case, messages); relative dates (never, today, yesterday, 2 / 13 days, 14 days -> date, future); `lastDoneByRoutine`; fake-repository rules for move, delete (unfiled, never deleted, active flag and other folders untouched), duplicate keeps / does not invent a folder, new routine starts unfiled, positions and collapse.
- Instrumented: `MigrationTest.migrate12To13...` (table and column exist, 3 routines keep id / name / `isActive` / source and have `folderId` NULL, history untouched, a folder and a filed routine work), contiguity now `(1..12)`, full chain now ends at 13 and opens the real database; `DaoRulesTest` (4): delete folder unfiles its routines in one transaction and deletes only the folder (other folder, routines, active flag, workout history untouched), positions / collapse / rename, move, duplicate through the real repository keeps the folder; `SmokeTest` (5): a folder with 3 routines shows "<name> (3)" with three cards, collapses to one line on tap and opens again, its menu shows Collapse folder / Add routine / Rename / Delete, a card menu has "Move to folder...", without folders everything is under "My routines (n)".
- **Existing tests changed because they asserted replaced behaviour:** `SmokeTest.routines_withFiveOthers_startCollapsed_andExpandOnTap` and `routines_withThreeOthers_startExpanded` (the "Other routines (n)" list from ui-polish-2, replaced by this spec) were rewritten as the folder tests above; `MigrationTest.everyMigrationIsRegisteredAndContiguous` (1..11 -> 1..12) and `fullChain_...` (version 12 -> 13) because the schema version moved. Fakes of `RoutineRepository` / `SettingsRepository` and two call sites (`RoutineRepositoryImpl(...)` in `DaoRulesTest`, `RoutineViewModel(...)` in `ViewModelsTest`) got the new members / parameters; no assertion was weakened.

## Verification (real output, filtered)
- `assembleDebug`, `testDebugUnitTest`, `assembleDebugAndroidTest`: BUILD SUCCESSFUL.
- Unit tests: 1,107 (1,089 before), 0 failures, 0 errors, 0 skipped.
- Instrumented on emulator-5554 (`adb install -r` + `am instrument`, no `connected*`): OK (112 tests; 104 before).
- Migration over the owner's real data: after `adb install -r` (no uninstall) the app started (no crash in logcat) and the Routine tab opened: "Your routines" with the "New folder" icon, then "My routines (15)" with 15 two-column cards; the active routine is unchanged (4-Day Upper/Lower Hypertrophy, "Active" chip). The spec expected 12; the emulator now holds 15 routines (it includes "Upper / Lower (from history)" from the earlier spec), so "12 routines" could not be compared literally. The migration test and the DAO/real-repository tests cover that no row is lost.

## Choices beyond / different from the spec
- The card list shows ALL routines (the active one too, with the chip), consistent with the checklist's "My routines (12)".
- "My routines" has a chevron instead of a "..." menu (it has no table row, so nothing to rename or delete).
- When renaming a folder its own current name is not counted as a duplicate.
- Add routine lists every routine not already in that folder (including ones in other folders; picking one moves it).
- `deleteFolder` and the unfile query are `protected`/`open` DAO members so the transaction is one Room `@Transaction`.
- Card names cut at 2 lines next to the menu icon, so long AI names end with "..." (e.g. "4-Day Upper/Low...").

## Not verified
- The folder flows on the emulator over real data (create "Upper Lower", Add routine, collapse and reopen the app, Move to folder -> No folder, delete the folder, history unchanged) were NOT driven: they create and delete folders in the owner's database. They are covered by the DAO, repository and `SmokeTest` tests above; the owner checklist items 2 to 5 remain for the owner.
- The relative date line ("Last done ...") was only seen as "Not done yet" on the emulator (no workout there has a routine id); the formatting is covered by the unit tests.
- Light theme and rotation of the new section were not looked at.
