# Spec: restyle-a (design system + Readiness, Profile, Generate, Summary)

Save as `docs/restyle-a-spec.md`. Run with `/implement-spec docs/restyle-a-spec.md`.
Report to `docs/reports/restyle-a-report.md`. `docs/restyle-b-spec.md` (Routine home, editor, Workout, Swap sheet) runs AFTER this one is tested and committed, and reuses everything built here.

Mockups: `docs/design/ui-design-v3/*.svg` (360x800; 1 SVG px = 1 dp/sp). Read the SVG source for exact positions, sizes and colours when this spec does not give a number.

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. This is a PRESENTATION-ONLY task. Make the smallest change that delivers it; do not refactor unrelated files.
- Do NOT change the model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`. Never log or print the API key.
- `domain/` and `data/` must not change, except the ONE optional addition allowed in section 6.4. No new thresholds, no new maths, no new AI payload content. Any number shown on screen comes from existing state or from `AutoFitConstants`, never a hard-coded copy.
- No schema change (database stays at version 5). No destructive migration.
- No new dependencies (no font libraries, no screenshot-test libraries, no icon packs beyond what is already in the build).
- Never weaken or delete existing tests. All 194 existing tests must still pass.
- Plan first: list the real names of the theme file(s), each screen composable, its ViewModel and UiState, and the nav graph. Say which values each screen already has in its UiState and which you need to expose (section 2.4).

## 1. Principle: keep behaviour, change the look
The mockups were drawn before routine-home, gestures-workout and swap-fix existed. **When a mockup's layout disagrees with a feature that is already built, keep the feature and apply the mockup's visual language to it.** Never remove a working action, gesture, dialog or state to match a picture. Text in the mockups is example data; use real data.

## 2. Design system (new, `presentation/theme/` and `presentation/common/ui/`)

### 2.1 Colours (`AutoFitColors.kt`)
| Token | Hex | Use |
|---|---|---|
| Ink | #000000 | primary text, primary buttons, selected chips, ticks |
| OnInk | #FFFFFF | text on Ink |
| Surface | #FFFFFF | screen background |
| Fill | #F4F4F4 | cards, unselected chips, input boxes, stepper buttons |
| Divider | #EFEFEF | list dividers, progress-bar track |
| Outline | #DFDFDF | outlined buttons and fields (1.4 dp stroke) |
| TextSecondary | #767676 | labels, captions, units |
| TextBody | #5A5A5A | body sentences on cards, unselected chip text |
| TextDisabled | #9C9C9C | disabled text, empty values ("--") |
| Recovered | #12714A | Green flag |
| Moderate | #A8741A | Yellow flag |
| Fatigued | #A8342A | Red flag, destructive (swipe Delete) |
| RecoveredDark / ModerateDark / FatiguedDark | #0E5C3C / #8A5E12 / #8A2A22 | text on a flag-tinted pill |

Flag tints: a card = flag colour at 6% alpha; a pill = flag colour at 12% alpha (Moderate 14%). Inactive bar segment = Ink at 9% alpha.
Colour is used **only** for readiness meaning (and the destructive red). Everything else stays monochrome.

Add one presentation helper: `ReadinessLevel.flagColor()`, `.flagDarkColor()`, `.flagLabel()` ("Green"/"Yellow"/"Red"), exhaustive `when`.

### 2.2 Theme (`Theme.kt`)
- `AutoFitTheme` with a `lightColorScheme`: primary = Ink, onPrimary = OnInk, background/surface = Surface, surfaceVariant and surfaceContainer* = Fill, onSurface = Ink, onSurfaceVariant = TextSecondary, outline = Outline, outlineVariant = Divider, error = Fatigued.
- **Light only** (mockups have no dark version): ignore system dark mode and turn dynamic colour off. Status bar: white with dark icons. Note this in the report as a known limitation.
- Font: the system sans (`FontFamily.Default`); no bundled font.

### 2.3 Type scale (`Type.kt`, sp; set these on the Material 3 `Typography` slots and use the slots in screens)
| Role | Size / weight / letter-spacing | Example |
|---|---|---|
| Hero number | 74 / Bold / -3.4 | target load "84.0", total volume "2,340" |
| Screen title | 30 / Bold / -1 | "Readiness", "Workout complete" |
| State headline | 27 / Bold / -0.7 | "Fully recovered", stat values "+1.7%" |
| Item title large | 21-23 / Bold / -0.5 | exercise name in a header, swap suggestion |
| Section title | 17 / SemiBold | "Session RIR" |
| Button | 15.5 / SemiBold | pill buttons |
| Body | 14-14.5 / Regular | sentences, list secondary lines |
| Label | 12.5-13 / Regular, TextSecondary | stat labels, field labels |
| Caption | 11-11.5 / Regular, TextSecondary | overline date, footnotes |
Units next to a hero number ("kg") use 25 sp Regular TextSecondary, baseline-aligned.

### 2.4 Shapes and sizes
Card corner 14 dp; content padding 16 dp inside cards; screen side gutter 20 dp. Primary/secondary button: full width, height 50 dp, fully rounded (25 dp). Chips: height 34 dp, radius 17 dp (large choice chips 46 dp / 23). Pills (status/flag): height 24 dp, radius 12. Stepper buttons: 34 dp circles on Fill. Progress bar: 4 dp, radius 2. Bottom-sheet top corners 24 dp with a 32x4 dp handle (#D8D8D8). Gaps between sections: 24-28 dp.

### 2.5 Shared composables (`presentation/common/ui/`, small, stateless, each with a `@Preview`)
`PrimaryButton`, `SecondaryButton` (outlined), `TextAction` (bold Ink text button), `ChoiceChip` (selected = Ink/OnInk, unselected = Fill/TextBody), `InfoChip` (read-only Fill pill), `FlagPill`, `StatusDotLine` (8 dp dot + caption text; dot colour passed in), `AppCard` (Fill), `FlagCard` (flag tint), `StatBlock` (value + label; optional value colour; "--" in TextDisabled when null), `StepperRow` (label left, minus / value / plus right), `ScreenHeader` (optional overline + title + optional subtitle), `SegmentedFlagBar` (3 segments, the active one in the flag colour, others Ink 9%), `HeroNumber` (number + unit).
Formatting helpers as PURE Kotlin in `presentation/common/format/` (no Android imports, so they get JVM tests): `formatKg(Double)` ("84.0", "28.75": keep two decimals only when needed, one decimal minimum), `formatSignedPercent` ("+1.7%"), `formatSignedDelta` ("+0.5", "-1.5"), `formatVolume` ("2,340"), `formatRelativeDay(date, today)` ("Today", "Yesterday", "3 days ago"; reuse the routine-home helper if one exists instead of writing a second one).

## 3. Readiness screen (mockups 01, 02, 03)
Top to bottom:
1. `ScreenHeader`: overline = today's date ("Thursday, 17 September"), title "Readiness".
2. **Health Connect card** (mockup 03, only when HC is not connected/granted and not skipped this session): `AppCard` "Connect your heart rate data" + body "AutoFit spots fatigue earlier with resting heart rate. Without it, readiness uses the reps you leave in reserve." + `PrimaryButton`-style small pill "Connect" (existing lazy permission request) + `TextAction` "Skip for now" (hides the card until the app restarts; ViewModel state, not persisted).
3. **State card** (after evaluation): `FlagCard` with `SegmentedFlagBar`, headline in flag colour: Green "Fully recovered", Yellow "Moderate fatigue", Red "Fatigued". Body: Green "Your body is ready for more load today.", Yellow "Hold your weights steady today.", Red "Back off today so next week can go up." Row: `FlagPill` (flag label) + caption: if Red and consecutive red flags >= 2, "<n> fatigued sessions in a row"; in RIR-only mode an outlined pill "RIR-only mode". Do NOT invent a green streak (the app does not track one).
   Before evaluation: no state card; show a short `AppCard` "Not evaluated yet. Until you evaluate, today's workout holds your loads (Yellow)." (this matches the YELLOW default).
4. **Stats row** (after evaluation): `StatBlock`s "Resting HR" (signed % deviation), "RIR delta" (signed), "Baseline bpm". RIR-only mode: RIR delta, then Resting HR as "--". Colour a value with a flag colour only when that signal's OWN classification is Yellow or Red (use the existing classification functions, e.g. `classifyRirDelta` and the RHR one; no new thresholds).
5. **Prescription card** (after evaluation): black card (Ink, radius 14), caption "Today's prescription" (#9C9C9C), headline (OnInk, 21 sp Bold), 8 dp flag-coloured dot on the right. Headline from the flag, with numbers formatted from `AutoFitConstants`: Green "Increase load" (+ " x%" only if the exact % is already available in state; do not compute it here), Yellow "Hold load, add one rep", Red "Reduce load 15%", deload "Deload, reduce load 20%". When deload: an extra `AppCard` "Volume cut to 70% as well" / "Two red days in a row triggers a full deload."
6. **Session RIR**: section title, `StepperRow`s with the existing steppers and existing pre-fill (keep both Target and Achieved if both exist today; the mockups vary).
7. Buttons: before evaluation `PrimaryButton` "Evaluate readiness". After: `SecondaryButton` "Re-evaluate" and `PrimaryButton` "Choose today's workout" ("Start deload session" when deload), navigating where the current button navigates.
8. When HC is connected: `StatusDotLine` (Recovered dot) "Health Connect syncing resting heart rate".
Screen scrolls; keep every existing behaviour (permission flow, fallback, evaluate).

## 4. Profile setup / edit (mockup 08)
- Header: "Set up your profile" (first launch) or "Your profile" (edit); subtitle "Shapes every routine AutoFit builds for you."
- Sections separated by `Divider` lines, each with a Label: "Experience level" (large `ChoiceChip`s), "Primary goal" (`ChoiceChip`s, wrap with `FlowRow`), "Training days per week" (stepper with the big number, 30 sp Bold, and "days a week" label), "Equipment access".
- Equipment keeps the REAL model (the mockup's "Dumbbells only / Bodyweight / Bands" chips are out of date): `ChoiceChip`s "Full gym" / "Home"; when Home, a caption "What do you have?" and multi-select `ChoiceChip`s for each equipment item (selected = Ink). Bodyweight is always included: show a disabled-looking selected chip "Bodyweight (always)" or a caption saying so.
- Bottom: `PrimaryButton` "Save profile", caption "You can change this anytime". Keep the existing "Regenerate now / Keep" dialog after saving a changed profile; restyle the dialog with the theme only.

## 5. Generate routine screen (mockups 06, 07, 10)
### 5.1 Navigation
If generation currently runs inline (no screen of its own), add a `generate` destination in the nav graph hosted by the EXISTING ViewModel that runs generation (or a thin one that calls the same use case; no duplicated logic). "Generate with AI" (empty state) and "Regenerate with AI" (after its existing confirm dialog) navigate here. On success, navigate to Routine home (pop the generate screen). Back while loading cancels the request job.
### 5.2 Idle (06)
`ScreenHeader` "Build your routine" / "Uses your profile and your last two workouts."; Label "Building from"; `InfoChip`s from the profile: goal, "<n> days a week", "Full gym" or "Home", experience; caption "Edit these in your profile settings." (tapping it opens Profile edit). Divider. `PrimaryButton` "Generate my routine"; caption centred "Only your last two sessions are sent, nothing else" (this is true by the token-pruning rule; keep it exact).
If a routine is saved: Divider, Label "Last generated", routine name (17 sp SemiBold) + `TextAction` "Open" (to Routine home); a relative time only if the saved routine already stores a timestamp.
**Do NOT build the mockup's "Anything to mention?" free-text box.** It would add user text to the AI payload; out of scope (future work).
### 5.3 Loading (07)
Chips at 40% alpha, centred progress indicator (Ink on Divider track), "Writing your routine" (17 sp SemiBold) and "Checking every exercise against the library", the button disabled (Fill background, TextDisabled text).
### 5.4 Failed (10)
`FlagCard` (Fatigued tint): `StatusDotLine`-style title "Generation failed" (FatiguedDark, SemiBold), body = message for the reason. Add `AiFailureReason.routineGenerationMessage()` next to `userMessage()` in `AiErrorMessages.kt`: same as `userMessage()` except HALLUCINATED_EXERCISE = "One exercise wasn't found in your local exercise library, so the whole routine was discarded rather than sent through partly." Below the body, when the rejected exercise name is available (section 6.4), an outlined box (white, #E2C4C0 stroke) with `Unrecognized: "<name>"` in FatiguedDark. Then `PrimaryButton` "Try again", the same caption, and the "Last generated" block.

## 6. Workout summary (mockup 09)
1. `ScreenHeader` "Workout complete" / "<day name>, <n> minutes".
2. Label "Total volume moved" + `HeroNumber` (volume, "kg").
3. Stats row: "Sets completed", "Average RIR", "Exercises". Keep the existing "session effort vs target RIR" information as a caption under the stats (e.g. "Target RIR 2.0, you averaged 2.1"); keep its existing wording logic.
4. Divider, Label "What you did", one row per exercise: name (15.5 SemiBold) + "<n> sets" (TextSecondary); right: best set "84.0 kg × 8" (bodyweight with no added kg: "× 20 reps"). Show all exercises (the screen scrolls).
5. `StatusDotLine` (Recovered dot) "Saved to your training history". Bottom `PrimaryButton` "Done" (existing navigation).

### 6.4 The one allowed non-UI change (optional)
If the routine validator already knows WHICH exercise name failed but the failure does not carry it to the UI, you may add an optional field (e.g. `rejectedName: String? = null`) to the existing failure result and fill it at the validation point. No other domain/data change. If this needs more than a few lines or touches the AI client, skip it and say so in the report (the box is then simply hidden).

## 7. Other screens in this run
Apply the theme to any remaining screen not covered by restyle-b (e.g. Health Connect rationale, first-launch gate, dialogs) by using the theme and shared components only; no layout changes.

## 8. Previews
Every restyled screen gets a stateless content composable (takes UiState + callbacks) with `@Preview`s for each mockup state: readiness Green / Red-deload / RIR-only Yellow / not evaluated, profile first-launch and Home-with-equipment, generate idle / loading / failed-hallucination / failed-offline, summary. Use fake UiState values. These previews are used for the report.

## 9. Unit tests (plain JVM)
- `formatKg`: 84.0 -> "84.0", 28.75 -> "28.75", 80.0 -> "80.0", 81.25 -> "81.25", 0.0 -> "0.0".
- `formatSignedPercent` / `formatSignedDelta`: positive gets "+", zero "0.0"/"+0.0" (pick one and test it), negative "-".
- `formatVolume`: 2340.0 -> "2,340"; 999.5 -> "1,000" (round half up; state the rule in a comment).
- `formatRelativeDay`: today, yesterday, 3 days ago (only if you created it; skip if reused).
- Readiness prescription headline: Green, Yellow, Red, deload strings built from `AutoFitConstants` (if the constants change, the text follows).
- `routineGenerationMessage()`: HALLUCINATED_EXERCISE gets the long text; every other reason equals `userMessage()`.
Formatting must use a fixed `Locale` (e.g. `Locale.US`) so tests and screens do not change with the device language.

## 10. Verification (Claude Code)
- `.\gradlew.bat assembleDebug --console=plain`
- `.\gradlew.bat testDebugUnitTest --console=plain`
- Report the real results (test count before and after). Do not commit.

## 11. Report (`docs/reports/restyle-a-report.md`)
Files changed; component list; values you had to expose in UiState (and from where); whether 6.4 was done; any mockup element skipped and why; test counts.

## 12. Owner emulator checklist (do not uninstall)
1. Readiness, not evaluated -> "Not evaluated yet" card; Evaluate -> state card, stats, black prescription card, Re-evaluate + Choose today's workout.
2. RIR-only (HC not connected): Connect card with Skip; Yellow card shows "RIR-only mode"; Resting HR shows "--".
3. Force Red twice (low achieved RIR, evaluate twice) -> deload headline, the 70% volume card, "Start deload session".
4. Profile edit: Home shows equipment chips; save with a routine -> the Regenerate/Keep dialog still appears.
5. Generate with AI -> loading screen -> Routine home. Airplane mode -> failed card with the offline message, Try again works once online.
6. Finish a workout -> summary matches mockup 09 with real numbers; Done returns as before.
7. Rotate on each screen: nothing resets or re-runs.
