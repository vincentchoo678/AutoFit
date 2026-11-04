# restyle-a report

Status: implemented. Nothing committed. Not run on a device or emulator (see "Could not verify").

## Verification (real output)
- `.\gradlew.bat assembleDebug --console=plain` -> `BUILD SUCCESSFUL`.
- `.\gradlew.bat testDebugUnitTest --console=plain` -> `BUILD SUCCESSFUL`.
- Tests, counted from `app/build/test-results/testDebugUnitTest/*.xml`: **208 run, 0 failures, 0 errors**.
  - Before: 194 (the figure in the spec; I did not re-run the old baseline).
  - After: 208. New: 6 `FormattersTest`, 6 `ReadinessPresentationTest`, 2 `AiErrorMessagesTest`.
  - No existing test was changed or removed.

## Files
**New**
- `presentation/theme/AutoFitColors.kt`, `Theme.kt`, `Type.kt`
- `presentation/common/ui/Buttons.kt` (`PrimaryButton`, `SecondaryButton`, `TextAction`)
- `presentation/common/ui/Chips.kt` (`ChoiceChip`, `InfoChip`, `FlagPill`, `OutlinedPill`, `StatusDotLine`, `Modifier.dimmed`)
- `presentation/common/ui/Cards.kt` (`AppCard`, `FlagCard`, `InkCard`)
- `presentation/common/ui/Stats.kt` (`StatBlock`, `StepperRow`, `StepperButton`, `ScreenHeader`, `SegmentedFlagBar`, `HeroNumber`, `SectionDivider`)
- `presentation/common/format/Formatters.kt`
- `presentation/readiness/ReadinessPresentation.kt`
- `presentation/routine/GenerateScreen.kt`
- Tests: `FormattersTest`, `ReadinessPresentationTest`, `AiErrorMessagesTest`

**Changed**
- `MainActivity.kt`: import moved to the new theme, plus white system bars with dark icons.
- `ReadinessColors.kt`: now uses the theme tokens. Adds `flagDarkColor()`, `flagLabel()` and a small `pillTintAlpha()`.
- `ReadinessScreen.kt`, `ReadinessViewModel.kt`
- `ProfileSetupScreen.kt`
- `WorkoutSummaryScreen.kt`
- `RoutineViewModel.kt`, `RoutineSelectionScreen.kt` (navigation hooks only)
- `AutoFitNavHost.kt`
- `AiErrorMessages.kt`
- 6.4 only: `AiOutcome.kt`, `CloudAiRepositoryImpl.kt`

**Removed**
- `ui/theme/{Color,Theme,Type}.kt` (the old purple Material template theme). The deletion is staged because I used `git rm`.

## Components
All in `presentation/common/ui/`, each with a `@Preview`:
- `PrimaryButton` (with a `compact` option), `SecondaryButton`, `TextAction`
- `ChoiceChip` (with a `large` option), `InfoChip`, `FlagPill`, `StatusDotLine`
- `AppCard`, `FlagCard`
- `StatBlock`, `StepperRow`, `ScreenHeader`, `SegmentedFlagBar`, `HeroNumber`

Added beyond the spec list: `InkCard`, `OutlinedPill`, `SectionDivider`, `StepperButton`.

**Formatters** in `presentation/common/format/Formatters.kt`: `formatKg`, `formatSignedPercent`, `formatSignedDelta`, `formatVolume`. They are pure Kotlin and fixed to `Locale.US` (a test sets the device locale to Germany).

`formatRelativeDay` was **reused** from `domain/routine/RoutineHome.kt`, so I wrote no second copy and no test for it.

## Values exposed in UiState
- `ReadinessUiState.baselineBpm: Int?`
  - It is the rounded average of `snapshot.sevenDayBaseline`, which `ReadinessViewModel` already holds during `evaluateTodayReadiness`.
  - It is not stored. After an app restart, a re-loaded evaluation shows "--" for Baseline bpm, while the Resting HR % still shows.
  - Showing it after a restart would need a `data`/`domain` change, which this spec forbids.
- `RoutineUiState.generationFailure` (message plus rejected name) and `generationSucceeded` (one-shot flag).
  - Generation failures no longer go into `errorMessage`, so a stale failure never appears on Routine home.
  - `RoutineViewModel` also gains `cancelGeneration()`, `onGenerationHandled()` and `clearGenerationFailure()`.
- Everything else already existed in UiState.

## Section 6.4: DONE
- `AiOutcome.Failure` gets an optional `rejectedName: String? = null`. The existing two-argument constructor calls still compile.
- It is filled at both rejection points in `CloudAiRepositoryImpl`:
  - an unknown exercise name;
  - the equipment guardrail, which is also fail-closed.
- Only the first rejected name is shown.
- No AI client change, no payload change, no schema change.

## Choices beyond the spec
- **Generate hosting.** The `generate?autoStart=` route reuses the existing `RoutineViewModel`, scoped to the Routine-selection back-stack entry. There is one generation code path and no thin duplicate.
- **Regenerate flow.** After the profile "Regenerate now" prompt, Routine selection navigates to `generate?autoStart=true`. The existing "Regenerate routine?" confirm dialog still comes first; I did not add a second confirm.
  - Confirming it opens Generate in its idle state, so the user taps "Generate my routine" (the dialog confirms intent, but generation does not auto-start from it).
- **Auto-start is consumed once.** It uses a `savedStateHandle` flag, so a rotation cannot send a second billed request.
- **Back during loading.** It cancels the job, so no routine is saved. The HTTP call itself may finish in the background, but its result is discarded.
- **Readiness RIR steppers.** They moved from `remember` to `rememberSaveable`, because the old code reset them on rotation (checklist item 7). Both Target and Achieved are kept.
- **Readiness: "Choose today's workout" before evaluation.** The spec shows only "Evaluate readiness" there, but the old screen always had the Choose button, so I kept it as a `SecondaryButton`. Remove it if you want the mockup literally.
- **Readiness: Profile entry.** The old Profile text button is kept, as a `TextAction` in the header row.
- **Readiness: Skip and "Use Health Connect again".**
  - "Skip for now" calls the existing `enableFallbackMode(true)`, the same as the old "Use RIR-only mode". It is ViewModel-only and not persisted.
  - The old "tap to re-enable Health Connect" chip became a `TextAction` ("RIR-only mode on. Use Health Connect again") so no feature was lost.
  - The Connect card keeps the old NotInstalled and UpdateRequired wording, without a Connect button.
- **Per-signal colouring.**
  - There was no public RHR classifier (the threshold logic is private in `EvaluateReadinessUseCase`), so I added `classifyRhrDeviation()` in presentation. It reads the same `AutoFitConstants` and adds no new numbers.
  - RIR uses the existing `classifyRirDelta`.
- **Green headline.** It is "Increase load" with no percentage. The exact % is not in state, and the spec says not to compute it here.
- **Equipment chips.** "Gym" is now labelled "Full gym". "Bodyweight (always)" is a caption, not a chip.
- **Summary.**
  - The old "Duration" tile became the subtitle ("<day>, <n> minutes", rounded, minimum 1).
  - The volume hero is hidden when total volume is 0 (bodyweight-only), as the old Volume tile was.
  - The Average RIR stat shows "--" when no target RIR was recorded.
  - The effort level pill and its "This feeds tomorrow's readiness check." caption are kept.
  - The old per-exercise "Volume" line was dropped to match mockup 09.
- **Typography.** `headlineSmall` is aliased to the screen-title style, so screens not yet restyled (restyle-b) pick up the new look.
- **Date overline.** It uses `Locale.ENGLISH`, because the app is English-only.

## Mockup elements skipped
- Mockup 01 "Day 3 recovered in a row": the app has no green-streak tracking (per spec).
- Mockup 06 "Anything to mention?" text box: out of scope (per spec).
- Mockup 06 relative time on "Last generated": the saved routine stores no timestamp.
- Mockup 08 equipment chips "Dumbbells only / Bodyweight / Bands": out of date; the real equipment model is used.
- Mockup status-bar clock: system-drawn, not ours.

## Known limitations
- **Light theme only.** The theme ignores system dark mode and dynamic colour, and the status and navigation bars are always white with dark icons.
- **Not yet restyled.** Routine selection, the routine editor and the Workout screen use the new theme colours and type slots but keep their layouts. They belong to restyle-b.
- **Working-tree docs deletions are not mine.** `git status` shows the old `docs/design/*.svg` as deleted and `docs/design/ui-design-v3/` as untracked. The v3 mockups were already moved before or during this run. I did not touch them.

## Could not verify
- I did not run the app, so none of the 7 owner emulator checks was done. They include visual fidelity to the mockups, Health Connect permission flow, airplane-mode failure, rotation, and Regenerate/Keep dialog.
- The `@Preview` functions compile but I did not render them, so there are no preview images. The preview names are:
  - Readiness: `ReadinessGreenPreview`, `ReadinessRedDeloadPreview`, `ReadinessRirOnlyYellowPreview`, `ReadinessNotEvaluatedPreview`.
  - Profile: `ProfileFirstLaunchPreview`, `ProfileHomeEquipmentPreview`.
  - Generate: `GenerateIdlePreview`, `GenerateLoadingPreview`, `GenerateFailedHallucinationPreview`, `GenerateFailedOfflinePreview`.
  - Summary: `SummaryPreview`.
- The Generate screen and its route only compile and are unit-checked indirectly; the nav wiring (the `getBackStackEntry` scoping) needs emulator confirmation.
