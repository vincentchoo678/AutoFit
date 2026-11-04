# Spec: smart-workout (automatic warm-up sets, plate calculator, settings)

Save as `docs/smart-workout-spec.md`. Run with `/implement-spec docs/smart-workout-spec.md`.
Report to `docs/reports/smart-workout-report.md`. Run order: 2 of 5.

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- `domain/` pure Kotlin; ALL numbers in `AutoFitConstants.kt`. All maths local. No schema change (v8). No new dependencies (settings use the platform `SharedPreferences` behind a domain port).
- **Warm-up sets never count:** they are not saved as performances, never feed progression, volume, PRs, readiness, history or the AI. Comment this where warm-up rows are built.
- Never weaken or delete existing tests.
- Plan first: name the compound/isolation field, how barbell exercises are identified (required equipment), the weight rounding helper, and where session rows are built.

## 1. Settings (new, small)
- Domain port `SettingsRepository` (+ `observe()` Flow of `AppSettings`), data impl on `SharedPreferences`. Later specs add fields to the same object.
- `AppSettings`: `autoWarmups: Boolean = true`, `barWeightKg: Double = 20.0`, `availablePlatesKg: List<Double> = [25, 20, 15, 10, 5, 2.5, 1.25]`.
- Profile hub row "Settings" -> Settings screen: section "Workout": switch "Automatic warm-up sets" (caption "Added before your first heavy lift for each muscle. They never count toward progress."), "Bar weight" (`ChoiceChip`s 20 / 15 / 10 kg), "Plates you have" (multi-select chips of the default list; at least one must stay selected).

## 2. Automatic warm-up sets
### 2.1 When (pure function `planWarmups`)
For each exercise in the session, in order, add warm-ups only if ALL hold: setting on; the exercise is **compound** and **weighted** (not bodyweight-reps basis); it has a prescribed working weight `W >= WARMUP_MIN_WORKING_KG` (30); it is the **first compound exercise for its primary muscle group** in the session (later lifts for the same muscle are already warm). First-time exercises with no weight get none until the user types a weight (then recompute for that exercise if no set of it is ticked).
### 2.2 Scheme
Steps `(fraction, reps)`: (0.40, 8), (0.60, 5), (0.80, 3) (constants). Weight = `fraction * W` rounded DOWN to the existing rounding step. For barbell exercises: replace any step below the bar weight with one "Empty bar × 10" step at the bar weight (at most one), and drop steps that equal the previous one or are >= W. For dumbbells/machines: drop steps below `WARMUP_MIN_STEP_KG` (5). Result is ordered light to heavy, max 3-4 rows.
### 2.3 UI
- Warm-up rows sit above the working sets, numbered "W1, W2...", in TextSecondary with a lighter Fill input, Previous column blank, RIR column hidden ("-"). Tickable (session-only state, no rest timer, no save). Swipe to remove a warm-up row (session only). A caption above them: "Warm-up (not counted)".
- The progress bar and "<n> sets" counts exclude warm-ups. Finish's "unticked sets" warning ignores warm-ups. Resume does not restore warm-up ticks (they are recomputed).
- If the working weight changes before any set of that exercise is ticked (user edits kg of set 1), recompute its warm-ups.

## 3. Plate calculator
- On barbell exercises only: a small `TextAction` "Plates" next to the exercise name (and long-press on a kg field opens it for that row's value).
- Sheet (`AutoFitSheet`): title "Plates for <84.0> kg"; a stepper to adjust the target (±2.5 kg); "Bar <20> kg" caption; result "Each side: 25 + 5 + 2.5" and a simple drawing: plates as Ink rectangles whose height scales with plate weight, mirrored on both sides of a bar line. If the target cannot be made exactly with the available plates, show the closest lighter and the next heavier load, e.g. "Closest you can load: 82.5 kg or 85 kg" with each side's plates. Target below the bar: "Lighter than the bar".
- Pure function `platesPerSide(target, bar, plates): PlateResult(exact: Boolean, perSide: List<Double>, loaded: Double, nextUp: PlateResult?)` using a greedy pass over sorted plates (each plate size unlimited pairs); document that greedy is exact for the standard denominations used.

## 4. Tests (JVM)
- `planWarmups` (default 1.25 kg rounding, bar 20 kg): W=100 barbell -> 40×8, 60×5, 80×3; W=40 barbell -> empty bar 20×10, 23.75×5, 31.25×3; W=80 barbell -> 31.25×8, 47.5×5, 62.5×3; W=25 -> none (below min); isolation -> none; second compound for the same muscle -> none; bodyweight -> none; setting off -> none; dumbbell W=30 -> 11.25×8, 17.5×5, 23.75×3.
- Recompute when the first set's weight is edited; not after a set is ticked.
- Warm-ups excluded from: set counts, progress bar, finish warning, saved performances (fake repo receives only working sets).
- `platesPerSide` with the default plates and a 20 kg bar: 100 -> 25 + 15 per side, exact; 84 -> not exact, closest 82.5 (25 + 5 + 1.25 per side), next up 85 (25 + 5 + 2.5); 20 -> empty bar; 15 -> lighter than the bar; with plates {20, 10, 5}: 72.5 -> closest 70 (20 + 5), next up 80 (20 + 10).
- Settings repository round-trip (fake prefs) and "at least one plate" validation.

## 5. Verification and report
Build + unit tests, real results, do not commit. Report: files, rounding behaviour, any scheme adjustment, test counts.

## 6. Owner emulator checklist
1. Start a workout whose first lift is barbell bench at 80 kg: three "W" rows 31.25×8, 47.5×5, 62.5×3, caption "not counted".
2. Tick warm-ups: progress bar and set counts do not change; finish summary volume excludes them; History shows no warm-ups.
3. Second chest exercise: no warm-ups. An isolation exercise: none.
4. Settings: turn warm-ups off -> next workout has none. Change bar to 15 kg and remove the 1.25 plates -> Plates sheet reflects it.
5. Plates on 84 kg: "Closest you can load" shows 82.5 and 85.
