# Task: custom routine builder (create from scratch, or edit the active routine)

Users can build their own routine or customise the AI-generated one. A routine is already stored as days of exercises
(`GeneratedRoutine` -> `RoutineDay` -> `RoutineExercise` with sets, rep range, target RIR) in the saved-routine layer, so the builder
produces the same structure and saves it with the same call. Everything downstream (readiness, overload, workout screen, summary) works unchanged.

No database change in this task: do NOT bump the Room version.

## Ground rules
- Follow CLAUDE.md. Smallest change that does the job; no unrelated refactors.
- Paths are LOGICAL package locations under `com.autofit`. Find existing files by name; match each file's own `package` line.
- Earlier work stays. Do NOT change model strings in ClaudeAiClient.kt. Do NOT read local.properties.
- Domain stays pure Kotlin. Tunable numbers go in `AutoFitConstants`.
- Manual routines never go through the AI guardrail by design: exercises are PICKED from the master library, so every name is valid by construction.
  Do not weaken the AI-path guardrails. Do not call the Cloud AI anywhere in this feature.
- Plain Material 3 for now (a visual restyle comes later).

## Verify (report real output; do not claim success without running)
1. `.\gradlew.bat assembleDebug --console=plain` : show ONLY lines starting with `e:`, containing `FAILED`, or the final BUILD line.
2. `.\gradlew.bat testDebugUnitTest --console=plain` : same filter.
3. Do not commit. Write your full report to `docs/reports/routine-builder-report.md`; print a five-line summary.

## Part A: domain (pure Kotlin) and constants
Add to `AutoFitConstants`:
```kotlin
// ---- Routine builder limits and defaults ----
const val BUILDER_MAX_DAYS = 7
const val BUILDER_MAX_EXERCISES_PER_DAY = 12
const val BUILDER_MAX_NAME_LENGTH = 40
const val BUILDER_MIN_SETS = 1
const val BUILDER_MAX_SETS = 10
const val BUILDER_MIN_REPS = 1
const val BUILDER_MAX_REPS = 50
const val BUILDER_MAX_TARGET_RIR = 5.0f   // step 0.5, same range as the Readiness steppers
// New-exercise defaults: compound = 3 x 6-10 @ RIR 2.0, isolation = 3 x 10-15 @ RIR 1.0
```
Create `domain/routine/RoutineEditing.kt` with pure functions (immutable in, new value out; never mutate):
- `defaultRoutineExercise(master: MasterExercise): RoutineExercise` using the compound/isolation defaults above.
- Routine edits: `addDay`, `renameDay`, `removeDay`, `addExercises(dayIndex, List<RoutineExercise>)` (skips names already in that day), `removeExercise`,
  `moveExercise(dayIndex, exerciseIndex, delta)` (no-op at the ends), `updateExercise(dayIndex, exerciseIndex, RoutineExercise)`. Out-of-range indices are no-ops, never exceptions. Respect `BUILDER_MAX_DAYS` and `BUILDER_MAX_EXERCISES_PER_DAY`.
- `validateRoutine(routine): List<RoutineIssue>` where `RoutineIssue` is a sealed type carrying enough context to show a message and to locate the problem:
  blank routine name; name too long; no days; blank or too-long day name; duplicate day names (case-insensitive); a day with no exercises;
  the same exercise twice in one day; sets outside the limits; reps outside the limits or `repRangeHigh < repRangeLow`; target RIR outside 0..5 or not a multiple of 0.5.
  An empty list means valid.

## Part B: editor screen
- New files: `presentation/routine/RoutineEditorViewModel.kt` + `RoutineEditorScreen.kt` (+ an exercise picker composable/file). StateFlow-based like the other screens.
- Modes: **new** (blank draft: name "My Routine", one day "Day 1") and **edit** (the current active routine, read once via `RoutineRepository.observeActiveRoutine().first()`).
  If edit mode finds no routine, fall back to a blank draft.
- Draft lives in the ViewModel as an immutable `GeneratedRoutine` plus `selectedDayIndex`; `isDirty` = draft differs from the loaded original.
- Layout: top bar with a back arrow (if dirty, confirm "Discard changes?" with Discard / Keep editing, also for the system back gesture) and a **Save** action;
  a routine-name field; day tabs with a "+" tab/button to add a day; for the selected day: rename and delete (confirm) actions, then the exercise cards.
- Exercise card: name, muscle group, and compact steppers for **sets**, **rep range low/high**, and **target RIR** (0.5 steps); buttons: move up, move down, remove.
  Below the cards: **Add exercises**.
- Exercise picker (full-screen route or large sheet): search field (name contains, case-insensitive), muscle-group filter chips (All, Chest, Back, Legs, Shoulders, Arms, Core),
  a switch "Include exercises that need other equipment" (default OFF). List source = `MasterExerciseRepository.getAll()`, filtered by
  `isAvailableWith(profile.availableEquipment)` (profile from `ProfileRepository.observeProfile()`; if no profile, treat as GYM), sorted by name.
  Multi-select with checkmarks, exercises already in the day shown as "Added" and not selectable, button **Add (N)**.
- Save: run `validateRoutine`. If there are issues, show them in a short list (and highlight the first one's day tab) and do NOT save.
  If valid, `RoutineRepository.saveAsActive(draft)`, then navigate back to Routine selection (it observes the saved routine, so it updates by itself).
  Saving replaces the active routine exactly as AI generation does.
- Day names are used as `routineDayName` in workout logs; renaming days is fine.

## Part C: entry points and navigation
- `AutoFitNavHost`: add route `routine_editor/{mode}` where mode is `new` or `edit`; wire the ViewModel Factory from the application's repositories (routine, masterExercise, profile).
- `RoutineSelectionScreen`:
  - No routine: keep the **Generate Routine** button (relabel "Generate with AI") and add **Build my own**.
  - Routine present: add **Edit routine** next to the existing Regenerate action. Regenerate keeps its existing confirm dialog.
- The existing profile and workout navigation must keep working unchanged.

## Part D: tests (pure JVM)
- `defaultRoutineExercise`: compound vs isolation defaults.
- Each edit function: normal case, out-of-range index no-op, max-days/max-exercises limits, `addExercises` skipping duplicates, `moveExercise` at both ends, immutability (original unchanged).
- `validateRoutine`: one test per issue type, plus a valid routine returns an empty list; duplicate day names differing only by case; `repRangeHigh < repRangeLow`.
- Do not delete or weaken existing tests.

## Known limitations (leave as is)
- One active routine at a time (saving replaces it; older ones stay as inactive history rows). No multiple saved routines, templates, copy-day or drag-to-reorder.
- The draft is not restored after process death.
- Regenerating with AI after customising replaces the custom routine (after the existing confirmation).
