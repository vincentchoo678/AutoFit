# Spec: progress-polish (bulk choices in the import review; Top weight default, % change range, cleaner chart)

Save as `docs/progress-polish-spec.md`. Run with `/implement-spec docs/progress-polish-spec.md`.
Report to `docs/reports/progress-polish-report.md`. Run order: after strong-import (it needs imported history to look right). No schema change.

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- All LOCAL, no AI. No new dependencies (draw the chart with Compose Canvas as today; Material3 `DateRangePicker` / `DatePicker` is already in Compose Material3).
- Pure logic (range filter, change %, axis ticks, year labels, nearest-point lookup) in `domain/` and JVM-tested; numbers in `AutoFitConstants.kt`. Composables stay small and stateless.
- Never weaken or delete existing tests.
- Plan first: the Exercise progress screen and its chart composable, whether the same chart composable is used by body measurements or the dashboard (if so, the axis/readout rules in 2c apply there too, but the default metric and the change range in 2a/2b are for exercise progress only), and the import review screen state.

## 1. Import review: decide many at once
Today every unmatched name needs its own decision. Add, at the top of the review list:
- **Create all as custom** (primary) and **Skip all** (secondary).
- They apply to every name that has NO decision yet; a name the user already set (for example "Match to...") is kept. Caption under the buttons: "Applies to 25 names without a decision."
- "Create all as custom" uses each name's inferred muscle group, equipment and type (strength or cardio, as the import already infers; "Assisted" names stay custom) and the shortening rule for names over 40 characters. Every row stays editable afterwards (change to Match or Skip, edit group/equipment).
- After the bulk action the rows show their chosen state and Apply is enabled. Nothing is saved until Apply.
- Tests: bulk create fills only undecided rows; explicit Match survives; Skip all; Apply enabled afterwards; inferred values used; a second bulk press changes nothing.

## 2. Exercise progress screen (opened from History / exercise)

### 2a. Defaults
- The metric chips are "Est. 1RM" and "Top weight"; **Top weight is selected by default** every time the screen opens (not persisted). Cardio exercises keep their minutes metric.
- Top weight per session = the heaviest working set weight; Est. 1RM per session = the best Epley estimate (sets up to 15 reps), as today.

### 2b. Range and % change
- Range chips under the metric chips: **1M, 3M, 6M, 1Y, All, Custom**. **3M is the default** (ends today, starts 3 months earlier).
- **Custom** opens a Material3 date-range picker (from date, to date; cannot pick the future; from <= to).
- The range scopes the chart and the three stats. Stats:
  - **Best**: best value inside the range (PR ring if it is a PR).
  - **Sessions**: number of sessions with the metric inside the range.
  - **Change**: `(last value in range - first value in range) / first value x 100`, one decimal, with a sign and a neutral/green/red tone (no change = neutral). Works for BOTH Est. 1RM and Top weight. The caption under it states the span, for example "11 Aug - 10 Nov" (day and month only, no year).
  - Fewer than 2 sessions in the range, or a first value of 0: Change shows "-" and the caption "Not enough sessions in this range". Never divide by zero.
- The Sessions list below the chart stays the full history (it is a log); add a small heading "All sessions".
- Changing range or metric recomputes instantly from the loaded data (no new query per tap beyond what exists today).

### 2c. Chart (reference: Apple Health weight chart)
- **X axis labels never contain the year.** Ticks show day-month or month only:
  - range up to 1M: a tick about every week ("11 Oct"); 3M and 6M: one tick per month ("Sep", "Oct", "Nov"); 1Y and All: month ticks thinned to fit (every 2 or 3 months).
  - The **year appears only in a small second row at the bottom** of the chart (like the reference's "2025" / "2026"), once at the start of each calendar-year segment visible in the range, plus the first visible segment. A thin vertical divider marks a year boundary.
- **Y axis**: 4 or 5 round ticks with the unit (for example 60 / 80 / 100 / 120 kg; for minutes, min), faint horizontal grid lines, padded min/max so the line never touches the frame.
- **Points**: small circles (about 3 dp) joined by a thin line, in the current palette (works in dark mode). Above `CHART_MAX_DOTS` (60) visible sessions the plain dots are hidden (line only) so they never merge into black blobs; PRs are always drawn as a larger ring.
- **Tap or drag** (scrubber, like the reference): a vertical line snaps to the nearest session and a rounded tooltip shows `120.0 kg x 10 - 10 Nov 2026` (the year IS shown here), plus "PR" when it is one; the selected dot grows. Dragging scrubs; tapping selects and the readout stays until the user taps elsewhere or changes range/metric. A light haptic tick when the selection moves to another session. The tooltip stays inside the chart bounds.
- Accessibility: the selected readout is also the chart's content description; "no data in this range" shows a centered message instead of an empty chart.
- Optional only if cheap: an expand button for a full-screen landscape chart. Skip it otherwise and say so in the report.

## 3. Tests (JVM unless noted)
- Range filter: 1M/3M/6M/1Y/All/Custom boundaries (inclusive), future date rejected, from > to rejected.
- Change %: top weight and e1RM; the example 60 -> 120 = +100.0%; falling values give a negative sign; one session or first 0 -> "not enough sessions"; same value = 0.0%.
- Defaults: opens on Top weight and 3M; the metric choice does not persist after leaving.
- Axis builder: tick density per range; month labels have no year; year row has one label per calendar-year segment; a range inside one year shows one year label; year boundary divider position.
- Y ticks: round values, padding, a flat series (all equal) still gets a sensible axis.
- Nearest point lookup for a touch x; tooltip text contains the year; PR flag; dots hidden above 60 points but PR rings kept.
- ViewModel: changing range/metric updates stats and chart together; session list unchanged.
- Import review (section 1) tests as listed there.
- Compose smoke: progress screen renders with 0, 1 and 128 sessions; review screen shows the two bulk buttons.

## 4. Verification and report
Build, unit tests, instrumented tests (`adb shell am instrument -w` if the Gradle connected task would uninstall the owner's app), real counts, do not commit.

## 5. Owner emulator checklist (do NOT uninstall)
1. Re-import (Remove imported data first, or use a fresh Strong file): on the review screen tap "Create all as custom" -> all rows set, Apply enabled; change one row back to Skip.
2. History -> Smith Machine Squat: opens on Top weight, range 3M, Change shows a % with "from-to" dates and no year.
3. Tap 1M, 6M, 1Y, All, then Custom (pick two dates): chart and stats follow; Est. 1RM shows its own % too.
4. X axis shows "Aug Sep Oct Nov" with no year; with All the years appear only in the bottom row.
5. Tap a dot, then drag across the chart: line snaps, tooltip shows weight x reps and the full date with year; no black blobs with 128 sessions.
6. A range with one session: Change shows "-" and the explanation.
7. Dark mode: chart, tooltip and year row readable.
