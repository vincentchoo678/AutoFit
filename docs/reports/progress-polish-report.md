# progress-polish report

Spec: `docs/progress-polish-spec.md`. Not committed. No schema change, no new dependency, no AI path touched.

## Changes

### 1. Import review: bulk choices
- `ImportViewModel`: `onCreateAllCustom()`, `onSkipAll()` (both fill only names with no decision, so an explicit "Match to..." survives and a second press changes nothing), `ImportUiState.undecidedCount`.
- "Create all" stores `CreateCustom(CustomDraft.from(item.inferred))`, so the inferred group/equipment/type is used, "Assisted" names stay custom, and the existing apply-time 40-character shortening still applies. Rows stay editable. Nothing is saved until Apply.
- `ImportScreen.kt`: "Create all as custom" (primary), "Skip all" (secondary), caption "Applies to N names without a decision."; `ImportActions` extended.

### 2. Pure logic (`domain/history/`, JVM-tested)
- `ProgressRange.kt`: `ProgressRange` (1M/3M/6M/1Y/All/Custom, default 3M), `DateBounds` (inclusive), `rangeBounds`, `checkCustomRange` (future and from > to rejected), `changeOver` (sealed `Change`, never divides by zero), `changeTone`, `spanCaption` ("11 Aug - 10 Nov", no year), `dayMonthYear`.
- `ChartAxis.kt`: time-proportional `fractionOf`, `xTicks` (weekly up to 1M, monthly for 3M/6M, thinned for 1Y/All, never a year), `yearRow` (one mark per calendar-year segment plus Jan 1 dividers), `yAxis` (4-5 round ticks, padded, flat series and non-negative data handled), `nearestIndex`, `showPlainDots`, `readoutText` (includes the year and "PR").
- `AutoFitConstants.kt`: `CHART_MAX_DOTS` (60), weekly/monthly day limits, max month ticks, start-tick gap, Y tick min/max, Y padding.

### 3. Exercise progress screen
- `ProgressView.kt` (new, pure): `buildProgressView` computes metric, range bounds, dots, Best (+PR flag), Sessions and Change from the already loaded sessions. TOP_WEIGHT is the default metric when available; cardio keeps minutes.
- `ExerciseProgressViewModel`: selection (metric, range, custom bounds) lives in the ViewModel state, not saved, so every open starts on Top weight and 3M. `onMetric`, `onRange`, `onCustomRange`. No extra query per tap.
- `ExerciseProgressScreen.kt`: metric chips, range chips, Material3 `DateRangePicker` (future dates not selectable), Best with a PR pill, Sessions and Change (green/red/neutral) plus span caption or "Not enough sessions in this range", "No data in this range." message, "All sessions" heading over the unchanged full log.

### 4. Chart (`LineChart.kt`, rewritten; also used by body measurements)
Faint grid, Y ticks with unit, padded range, day-month/month labels, small year row with thin dividers, thin line with ~3 dp dots (hidden above 60 sessions), PRs always a ring, tap/drag scrubber with snapping vertical line, enlarged selected dot, rounded tooltip kept inside the chart, light haptic on selection change, readout used as content description. Body measurements now uses the same chart (always spanning all entries).

## Verification (real output)
- `.\gradlew.bat assembleDebug testDebugUnitTest`: BUILD SUCCESSFUL. Unit tests summed from `build/test-results`: **785 tests, 0 failures, 0 skipped** (743 before this work; +42: `ProgressRangeTest` 11, `ChartAxisTest` 16, `ExerciseProgressViewModelTest` 11, `ImportViewModelTest` +4).
- Instrumented: debug and test APKs installed with `adb install -r` (data kept, nothing uninstalled), then `adb shell am instrument -w com.autofit.test/androidx.test.runner.AndroidJUnitRunner`: **OK (53 tests)** on emulator-5554, including `SmokeTest` (14; new: progress with 0, 1 and 128 sessions, import review bulk buttons).
- No existing test was changed or removed.

## Choices beyond the spec
- X positions are time-proportional (needed for month ticks and the year row), including on the measurements chart.
- A month tick is also drawn at the range start (for example "Aug" for a 3M range starting 10 Aug) when the next month starts 10 or more days later, to match the checklist's "Aug Sep Oct Nov".
- The Change caption shows the dates of the first and last session in the range, not the range edges.
- Tapping far (over 24 dp) from every session clears the selection; tapping near one selects it. Dragging always scrubs.
- Readout uses the app's existing "×" glyph ("120.0 kg × 10 - 10 Nov 2026"), not the letter x. Est. 1RM readout is "152.0 kg e1RM".
- The caption reads "Applies to 1 names ..." for one name (the spec's wording, no plural handling).
- `changeText` and `chartDescription` in `ProgressMath.kt` are no longer used by the screen; kept because existing tests cover them.

## Not done / not verified
- Optional full-screen landscape chart: skipped (not cheap).
- Visuals, gestures, haptic feel, the date-range dialog and dark mode were NOT checked by eye. The smoke tests only assert that things render. The owner checklist (spec section 5) was not run.
- The debug app on emulator-5554 was updated in place with `adb install -r` to run the tests.
