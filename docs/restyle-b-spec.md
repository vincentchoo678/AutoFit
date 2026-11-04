# Spec: restyle-b (Routine home, editor, Workout, Swap sheet)

Save as `docs/restyle-b-spec.md`. Run with `/implement-spec docs/restyle-b-spec.md` ONLY after `restyle-a` is tested and committed.
Report to `docs/reports/restyle-b-report.md`.

Mockups: `docs/design/ui-design-v3/04_routine.svg`, `05_workout.svg`, `11_swap_sheet.svg` (360x800; 1 SVG px = 1 dp/sp).

## 0. Ground rules (all of restyle-a section 0 applies)
- Presentation-only. `domain/` and `data/` do not change. No schema change, no new dependencies, no new maths.
- Reuse the restyle-a theme, tokens, shared composables and formatters (`presentation/theme/`, `presentation/common/ui/`, `presentation/common/format/`). Do not create second versions of them; if one is missing a parameter you need, add the parameter.
- Do NOT change the model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- Never weaken or delete existing tests; all current tests must pass.
- Plan first: list the real composables, UiState fields and gesture code (swipe, drag, rest divider) you will touch.

## 1. Principle (stronger here than in restyle-a)
These three mockups were drawn BEFORE routine-home, gestures-workout and swap-fix. **Every built behaviour stays**: the routine folder grid and preview sheet, the per-set table with tick/untick, rest dividers, swipe to delete sets and rest, long-press reorder mode, Add Exercises, Cancel/Discard, rest timer, finish confirmation, all five swap-sheet states and the "untick to swap" rule. Take the mockups' visual language and the specific elements listed below. Do not convert the workout into the mockup's one-exercise-at-a-time layout.

## 2. Routine home and preview sheet (mockup 04 + built features)
- Header: Caption overline "Built for you" (AI routine) or "Your routine" (custom); title = routine name (30 sp Bold, may wrap to 2 lines); subtitle from the profile: "<Goal>, <experience>, full gym access" or "..., home equipment" (lower-case after the first word, as in the mockup). The "..." menu (Edit routine, Regenerate with AI, Build new routine) stays at the top-right as an icon button.
- Day-card grid (2 columns, 12 dp gap): `AppCard` cards, day name 17 sp SemiBold, exercise summary 13 sp TextBody (max 3 lines, ellipsis), "Last done: <relative>" or "Not done yet" as Caption at the bottom. Pressed state: slight darkening of Fill (no ripple colour other than Ink at low alpha).
- Preview sheet (opened from a card) uses mockup 04's list style: per exercise, name 17 sp SemiBold + "<Muscle group>, <equipment>" 13 sp TextSecondary on the left; right-aligned "<sets> × <min>-<max>" 15 sp SemiBold and "RIR <n>" Caption below; Divider between rows. Footer `StatusDotLine` (Recovered dot) "<n> exercises, <m> sets, all verified" (true for both AI and custom routines, since both are library-only by construction). `PrimaryButton` "Start workout".
- Empty state: `ScreenHeader` "No routine yet" / "Let AutoFit build one from your profile, or pick exercises yourself."; `PrimaryButton` "Generate with AI" (to the restyle-a Generate screen) and `SecondaryButton` "Build my own".

## 3. Routine editor and exercise picker (no mockup; apply the system)
- Exercise cards are `AppCard`s; name 17 sp SemiBold, "<muscle>, <equipment>" secondary line; sets/reps/RIR use the shared stepper style (34 dp Fill circles, value 15.5 sp SemiBold).
- Day selector: `ChoiceChip`s in a horizontally scrolling row (the mockup's "Push A / Pull A / Legs" pills), selected = Ink.
- Swipe-to-delete background: Fatigued with white "Delete" text, card radius 14. Reorder mode: the lifted item gets Fill background and a 4 dp shadow; others stay white.
- Picker: search field outlined (Outline, radius 14); rows like the preview sheet; unavailable exercises are not shown (existing rule), so no disabled styling is needed.
- Validation messages: Fatigued text 13 sp under the relevant item, no red boxes.
- Save button: `PrimaryButton` at the bottom.

## 4. Workout screen (mockup 05 language on the existing table)
### 4.1 Top area
- 4 dp progress bar at the very top (track Divider, fill Ink) = ticked sets / total sets in the session.
- Overline Caption "<day name>" + a running clock (existing duration) on the right; Finish keeps its existing placement and action, styled as `PrimaryButton` if it is a bottom button or as bold `TextAction` if it is in the top bar.
- Today's readiness line: `StatusDotLine` with the flag colour dot and the existing text (e.g. "Green, increase load"); "Not evaluated, holding loads (Yellow)" when it is the default.
### 4.2 Each exercise block
- Overline Caption "Exercise <i> of <n>"; name 21 sp Bold; the existing "..." menu (swap and others) as an icon button on the right. If there is a single Swap action the menu can stay; do not move swap out of the menu unless it is the only menu item.
- **Prescription callout** under the name (mockup's tinted box): `FlagCard` in the flag tint, radius 14, with a dot, a SemiBold line in the flag-dark colour and a TextBody second line. Line 1 from the existing prescription result, e.g. "Up 5.0% from 80.0 kg", "Same as last time: 80.0 kg, add one rep", "Down 15% from 80.0 kg", "Deload: 64.0 kg, 70% volume"; line 2 the reason ("Fully recovered, beginner progression"). Use values that already exist in the prescription result; if the % or the previous weight is not in UiState, expose it from the EXISTING result (no recalculation in the UI). First-time exercise: neutral `AppCard` "First time: enter a starting weight". Bodyweight exercise: "Bodyweight: log reps, +kg optional".
- "Swapped in" `InfoChip` under the name when this exercise was swapped this session (a presentation-only flag in the exercise UiState, set on swap Confirm). "Added" chip likewise for Add Exercises.
- Caption "<sets> sets of <min>-<max> reps at RIR <n>".
### 4.3 Set table (keep the columns: Set | Previous | kg/+kg | Reps | RIR | tick)
- Header row: Caption, TextSecondary.
- Inputs: Fill boxes, radius 10, value 15 sp SemiBold, no underline/indicator; focused = 1.4 dp Ink border.
- Tick: 24 dp circle. Ticked = Ink fill with white check; the next unticked set = 1.6 dp Ink outline; later sets = 1.6 dp #E4E4E4 outline. Ticked rows: number column bold Ink; values stay editable as today.
- Previous column: TextSecondary 13 sp ("80.0 × 8", bodyweight "20 reps").
- Rest divider under each set: a Divider line with the rest time centred in an 11 sp TextSecondary label on a white background ("3:00"); "No rest" when removed; while the timer runs for that set, show the countdown in Ink SemiBold.
- Swipe reveal: Fatigued background, white "Delete" label (sets) / "Remove rest" (rest divider). The row and its divider slide together, as today.
- "+ Add set (<rest>)" as a `TextAction` under the table.
### 4.4 Bottom of the list
`SecondaryButton` "Add exercises"; `TextAction` "Cancel workout" in Fatigued (it opens the existing "Discard workout?" dialog). Reorder mode: a simple list of names in `AppCard` rows (radius 14), the lifted one with a 4 dp shadow; "Add exercises" and "Cancel workout" at the bottom as in the reference.
### 4.5 Dialogs
Finish confirmation and "Discard workout?": Material 3 `AlertDialog` with the theme; destructive confirm text ("Discard") in Fatigued, the safe action ("Keep training") as Ink.

## 5. Swap sheet (mockup 11, keep all five states from swap-fix)
- Sheet: white, top corners 24 dp, handle 32x4 dp #D8D8D8; scrim Ink at 40%.
- Header: "Swap exercise" (21 sp Bold); subtitle "<Muscle group>, same target muscle group".
- **Suggestion**: source pill (Fill, height 24) with an 8 dp dot:
  - CACHE: Recovered dot, "Saved suggestion"; caption under the name "No AI call needed for this swap".
  - AI: Ink dot, "Suggested by AI"; caption "Checked against your exercise library".
  - Manual pick from the list: Ink dot, "Your pick"; no caption.
  Then the exercise name (23 sp Bold), "<equipment>, <compound/isolation if known>" TextSecondary, the AI reason (TextBody, max 2 lines, hidden if blank), Divider, "Replacing <current>" Caption. Buttons side by side: `SecondaryButton` "Keep original" (was Cancel) and `PrimaryButton` "Confirm swap" (was Confirm). `TextAction` "Pick from a list instead" above them.
- **Loading**: same header; centred progress indicator; "Finding an alternative for <exercise>..."; `TextAction` "Pick from a list"; `SecondaryButton` "Keep original" cancels.
- **Failed**: a `FlagCard` (Fatigued tint) with the friendly message (FatiguedDark title line "AI unavailable", TextBody message + "You can pick an alternative from the list instead."), then the candidate list.
- **Candidate list**: rows like the routine preview list (name SemiBold, equipment secondary), a selected row gets Fill background and an Ink check; Confirm row appears as above.
- **No candidates**: `AppCard` with the existing message; single `PrimaryButton` "Close".

## 6. Previews
Stateless content composables with `@Preview`s: routine home (AI routine, custom routine, empty), preview sheet, editor, workout (mid-session with ticked/next/later sets and a running rest timer; first-time exercise; bodyweight exercise; reorder mode), swap sheet (each of the five states, plus CACHE vs AI suggestion).

## 7. Unit tests
Add JVM tests only for any new pure helper (e.g. the prescription-callout text builder from the prescription result: Green, Yellow-met, Yellow-not-met, Red, deload, first-time, bodyweight). Use `Locale.US` formatting via the restyle-a formatters.

## 8. Verification (Claude Code)
- `.\gradlew.bat assembleDebug --console=plain`
- `.\gradlew.bat testDebugUnitTest --console=plain`
- Report the real results (test count before and after). Do not commit.

## 9. Report (`docs/reports/restyle-b-report.md`)
Files changed; UiState fields added (all presentation-only) and where their values come from; any mockup element skipped and why; confirmation that every gesture and dialog from gestures-workout and every swap state from swap-fix still exists; test counts.

## 10. Owner emulator checklist (do not uninstall)
1. Routine home: header, grid, "Last done"; open a card -> styled preview with "all verified" line; Start workout.
2. Workout: progress bar moves as you tick; ticks show filled / next / later states; prescription callout colour matches today's flag.
3. Swipe a set (Delete) and a rest divider (Remove rest -> "No rest"); long-press reorder; Add exercises; Cancel workout -> Discard dialog. All behave exactly as before the restyle.
4. Rest timer countdown shows on the divider of the set just ticked.
5. Swap: cached exercise -> "Saved suggestion" pill; new exercise -> "Suggested by AI"; airplane mode -> Failed card + list; pick -> "Your pick"; "Keep original" closes without change; "Confirm swap" shows the "Swapped in" chip.
6. Editor: day chips, steppers, swipe delete, drag reorder, Save.
7. Rotate on Workout mid-session: nothing resets.

## 11. Report screenshots (owner, after this run is committed)
Take each at 1080x2400 (Pixel 8) with real data: Readiness Green, Red/deload, RIR-only; Profile (Home); Generate idle, loading, failed; Routine home; preview sheet; Workout mid-session; reorder mode; swap sheet (suggestion and failed); Summary. Save under `docs/screenshots/` with the mockup number in the file name (e.g. `05_workout.png`) so the report can show mockup vs build side by side.
