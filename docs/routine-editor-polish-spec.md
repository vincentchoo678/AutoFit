# Spec: routine-editor-polish (fresh-profile routine builder fixes)

Run order: **UI-1** (owner findings from the fresh-profile test, 17 Nov; run before `readiness-history`, commit the previous spec
first). `/implement-spec docs/routine-editor-polish-spec.md`. Report to `docs/reports/routine-editor-polish-report.md`.
Schema change: **no**. UI only: no maths, no AI payload changes.

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change; `domain/` stays pure Kotlin; nothing in `data/ai/`; new numbers in `AutoFitConstants`.
- Never weaken or delete existing tests; if an existing test asserts behaviour this spec changes, STOP and list it first.
- Never a Gradle `connected*` task; install nothing on an emulator. Never change model strings; never read `local.properties`.
- Plan first. File names below come from a code read on 17 Nov (commit `ebdaf6b`).

## 1. Changes
### 1.1 Title matches the mode (`RoutineEditorScreen.kt`, route modes in `AutoFitNavHost.kt`)
The editor has three modes: `EDITOR_MODE_NEW`, `EDITOR_MODE_EDIT`, `EDITOR_MODE_HISTORY`, but the title only knows history.
Pass the mode into `RoutineEditorUiState` (replace or extend `isFromHistory`). Titles: NEW "New routine", EDIT "Edit routine",
HISTORY "Review your routine" (unchanged). The discard dialog wording stays.

### 1.2 Gentle reminders (`GentleRemindersCard`)
- NEW mode: never shown.
- EDIT and HISTORY: shown only when the draft has at least one exercise (an empty routine produced "Chest (0, aim for 12-18)" for
  every group, which is noise). `routineReminders()` itself is unchanged.

### 1.3 Exercise picker (`ExercisePicker.kt`)
- `includeOtherEquipment` defaults to **true**. The switch now works as "hide what I can't use".
- Typing into Search when the box was empty sets the muscle chip to "All" (so "Walk" under "Back" finds the cardio items). The
  user can still tap a chip afterwards to narrow the results.
- `MUSCLE_FILTERS` order: All, **Cardio**, Chest, Back, Legs, Shoulders, Arms, Core. (Cardio already existed but sat off-screen at
  the end of the chip row.)

### 1.4 Detail line without repeats (`exerciseDetailLine` in `RoutineHomePresentation.kt`)
Cardio seeds have muscle group "Cardio" AND equipment type "Cardio", so rows read "Cardio, Cardio". Drop the equipment part when it
equals the muscle group (ignore case): Treadmill Walk -> "Cardio". All other rows are unchanged ("Chest, Barbell").

### 1.5 Day controls: drag to reorder plus one menu (`RoutineEditorScreen.kt`)
Remove the two text rows ("Rename day / Delete day" and "Move day left / Move day right"). Replace with:
- **Long-press a day chip and drag it sideways** to reorder (haptic tick on pick-up, the chip follows the finger, the others slide,
  drop commits via the existing `moveSelectedDay` logic or a new `moveDay(from, to)` in the ViewModel). `HoldReorderState` in
  `common/ReorderableList.kt` is vertical only: write a small horizontal version for the chip row, do not rewrite the vertical one.
  The tap still selects the day; horizontal scrolling of the chip row still works when nothing is held.
- **A "more" icon button (MoreVert)** next to the "+" Add day button, acting on the selected day, opening a dropdown:
  "Rename", "Move left", "Move right" (disabled at the ends; kept for TalkBack users who cannot drag), "Delete" (red, existing
  confirm dialog). Hidden when there are no days. Content description "Options for <day name>".
- No change to day limits (`BUILDER_MAX_DAYS`).

## 2. Tests
- `exerciseDetailLine`: "Cardio","Cardio" -> "Cardio"; "Chest","Barbell" unchanged; null cases unchanged.
- ViewModel: `moveDay(from, to)` keeps exercises with their day and keeps the selection on the moved day; out-of-range is a no-op.
- Title and reminder visibility per mode: pure function or ViewModel state test (no Compose test needed unless one exists to extend).
- Picker: if the filter logic is pulled into a pure function, test "query typed -> group All" and the default switch value.

## 3. Owner emulator checklist (SECOND emulator, emulator-5556)
1. Routine tab -> Build your own: title "New routine", no reminders card.
2. Add exercises: the equipment switch is ON; chips show All, Cardio, Chest...; tap Back, type "Walk": chip jumps to All and the
   treadmill items show with detail "Cardio" (not "Cardio, Cardio").
3. Add Day 2 and Day 3. Long-press Day 3, drag it before Day 1: order and exercises follow. A short tap only selects.
4. Menu: Rename, Move left/right (disabled at the ends), Delete with confirm. No "Move day" text rows left.
5. Save, reopen the routine: title "Edit routine", reminders card shows (routine has exercises).
6. Dark and light theme, font scale 1.3: chip row and menu still readable.
