# Spec: multi-routine (many routines, one active, nothing wiped; quick-start workout)

Save as `docs/multi-routine-spec.md`. Run with `/implement-spec docs/multi-routine-spec.md`.
Report to `docs/reports/multi-routine-report.md`. Run after the copy-polish prompt is committed. `resume-workout` runs after this.

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- `domain/` pure Kotlin; numbers in `AutoFitConstants.kt`; reuse the theme, components, formatters, routine editor and picker. No new dependencies.
- **Schema change: version 6 -> 7.** Explicit migration only, never destructive; existing data (the current routine, all workouts) must survive. Check the exported `7.json`.
- **AI path unchanged:** generation still sends the same pruned payload and is validated fail-closed. A generated routine becomes a NEW saved routine; nothing else about the AI changes.
- **No data loss by design:** no action in this spec may delete a routine without an explicit confirm, and deleting a routine never deletes workout history.
- Never weaken or delete existing tests.
- Plan first: show the current `saved_routines` entity/columns and how "the active routine" is found today (fixed id? single row?), where the routine name lives (column or JSON), every caller that reads "the" routine (routine home, Today Up next, generate, editor, profile "Regenerate now", workout start, "Last done"), and the exact migration SQL next to the new entities.

## 1. Model
- A **routine** = name + ordered list of **workout days** (each day = ordered exercises with sets / rep range / target RIR), exactly as today. No limit on routines or days beyond the existing editor validation.
- Exactly **one routine is active** (or none if the user deleted them all). The active routine drives Today "Up next" and is shown first on the Routine tab.
- New metadata per routine: `source` (`AI` / `CUSTOM`; existing row = `AI` if it was generated, else `CUSTOM`, or `UNKNOWN` if the code cannot tell; pick the honest option and say which in the report) and `createdAtMillis` (existing row = migration time). This also fixes two known gaps: "Built for you" vs "Your routine", and the date on "Last generated".

## 2. Schema (v7)
- `saved_routines`: allow many rows; add `isActive INTEGER NOT NULL DEFAULT 0`, `source TEXT NOT NULL DEFAULT 'UNKNOWN'`, `createdAtMillis INTEGER NOT NULL DEFAULT 0`; if the name is not a column today, add `name TEXT NOT NULL DEFAULT ''` and back-fill it from the JSON in code on first read (or keep it in the JSON and do not add the column: choose the one with the smaller migration and explain). Migration marks the existing row active and sets `createdAtMillis` to the migration time. If the old design relied on a fixed id (e.g. 1), new rows get auto ids; the old row keeps its id.
- `workout_logs`: add `routineId INTEGER` (NULLABLE, **no foreign key**, so deleting a routine never touches history). New workouts store the routine they came from (null for quick-start). Old rows stay null.
- Data enum `RoutineSourceDb` <-> domain `RoutineSource` with exhaustive `when` mappers.
- Repository port (domain): `observeRoutines()`, `observeActiveRoutine()`, `getRoutine(id)`, `saveNew(routine, source): id`, `update(routine)`, `setActive(id)` (one transaction: all others inactive), `rename(id, name)`, `duplicate(id): id` (name "<name> (copy)", source CUSTOM, not active), `delete(id)` (if it was active, no routine becomes active; the UI then shows the empty state or asks to pick one).

## 3. "Last done" and "Up next" with several routines
- A day's "Last done" = newest completed workout with `routineId == this routine AND routineDayName == day name`; for legacy rows (`routineId IS NULL`) fall back to matching by day name **only for the routine that was active at migration** (store its id in the migration or treat legacy rows as belonging to the oldest routine; choose the simplest correct one and explain).
- `nextRoutineDay` uses the same matching for the active routine.
- History cards may show the routine name under the day name when `routineId` is set and the routine still exists.

## 4. Routine tab (screen)
- Header "Routines". **Active routine** first: the existing folder header (overline "Built for you" for AI / "Your routine" for custom, name, profile subtitle), day-card grid and preview sheet with Start workout, exactly as today. A small Ink `InfoChip` "Active".
- Below: section "Other routines" (hidden if none): `AppCard` rows: name (17 sp SemiBold), "<n> workouts, AI" or "<n> workouts, custom" + "created 3 Nov" (TextSecondary). Tap -> opens that routine's day grid (same screen layout, read the selected routine; its preview sheet can Start a workout from it too). Its "..." menu: **Set as active**, Edit, Rename, Duplicate, Delete.
- Active routine "..." menu: Edit, Rename, Duplicate, Regenerate with AI, Delete.
- **"New routine"** `PrimaryButton` (or a `+` in the header) opens a sheet with three options: "Generate with AI" (-> Generate screen), "Build my own" (-> editor, empty), "Duplicate <active name>". Every new routine is saved as a NEW row; after Generate or Build, ask with a dialog "Make <name> your active routine?" (Make active / Keep current). Nothing is ever overwritten.
- **Regenerate with AI** (dialog text updated): "AutoFit will build a new routine from your profile. Your current routine is kept in Other routines." -> Generate -> saved as new + made active.
- Profile edit "Regenerate now" follows the same rule (new routine, made active, old kept).
- Delete: dialog "Delete <name>? Your workout history is kept." Delete (Fatigued) / Cancel. Deleting the active one: if others exist, show a picker "Choose your active routine" (or none).
- Rename: dialog with a text field (1-40 chars, trimmed, non-empty; duplicates allowed).
- Empty state (no routines): unchanged ("Generate with AI" / "Build my own").
- The editor gains a **name field** at the top (default "My routine"), and day names stay editable. "Add day" / remove day / reorder days work as today (the editor already supports days; if reordering days is missing, add it with the existing drag pattern).

## 5. Quick start (empty workout)
- Routine tab (below the active routine) and Today (under Up next, `TextAction`): **"Start an empty workout"**.
- Opens the Workout screen with no exercises, day name "Quick workout", `routineId = null`, and the Add exercises picker opened immediately. Everything else (prescription for exercises with history, rest timer, swap, finish, discard) works as in a routine workout. Readiness assessment runs as usual.
- Finish with no ticked sets = the existing empty-session discard.
- Quick workouts appear in History ("Quick workout") and never affect "Last done" / "Up next".

## 6. Tests (JVM, fake repositories)
1. `setActive` leaves exactly one active.
2. Generate saves a NEW routine; the previous one still exists (count +1); "Make active" switches, "Keep current" does not.
3. Duplicate: copy has "(copy)", CUSTOM, not active, same days.
4. Delete active with others present -> no active until one is chosen; history count unchanged.
5. Last done / nextRoutineDay with two routines that both have a "Push A" day: only the matching routine's workouts count; legacy null rows count only per the chosen legacy rule.
6. Quick workout: `routineId` null, excluded from Last done / Up next.
7. Mappers for `RoutineSource` (all values both ways).
8. Rename validation (empty, 41 chars, whitespace trimmed).
(Room migration is checked on the emulator, not on the JVM; say so.)

## 7. Verification and report
Build + unit tests, real results, do not commit. Report: migration SQL + exported schema check, the legacy "Last done" rule chosen, `source` back-fill choice, files, test counts.

## 8. Owner emulator checklist (do NOT uninstall: the 6 -> 7 migration must run on your data)
1. Update over the old build: your routine is there, marked Active; History intact; Last done still correct.
2. New routine -> Build my own -> name it "Upper/Lower", 2 days -> "Make active?" Keep current -> it appears under Other routines; the old one is untouched.
3. Set "Upper/Lower" active -> Today Up next uses it; its day cards say "Not done yet".
4. Start a workout from a NON-active routine's preview -> finish -> its Last done updates, the active one's does not.
5. Regenerate with AI -> new routine becomes active, the old one is in Other routines.
6. Duplicate, rename, delete (active and non-active): confirms appear; history is never affected.
7. Start an empty workout from Today -> picker opens -> log sets -> finish -> "Quick workout" in History; Up next unchanged.
