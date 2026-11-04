# Spec: dashboard-measurements (Today dashboard, body measurements, local insights)

Save as `docs/dashboard-measurements-spec.md`. Run with `/implement-spec docs/dashboard-measurements-spec.md`.
Report to `docs/reports/dashboard-measurements-report.md`. Run order: last (after `navigation-history` is committed). Target: committed by 18 Nov (code freeze 21 Nov).

## 0. Ground rules (repeat of CLAUDE.md, all apply)
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`.
- `domain/` pure Kotlin; numbers in `AutoFitConstants.kt`; reuse theme, components, formatters, `LineChart`, week helpers, PR detection and `HistoryRepository` from earlier specs. No new dependencies.
- **This spec changes the schema: version 5 -> 6** (section 2). Explicit migration only, never destructive. Check the exported `app/schemas/.../6.json` matches the entity.
- **Hybrid boundary:** measurements and dashboard insights are LOCAL. Nothing in this spec is sent to the AI and no AI call is added. Insights are template sentences filled with locally computed numbers, not generated text. Say so in a comment at the insight builder.
- Never weaken or delete existing tests.
- Plan first: show the migration SQL and the entity side by side, and list which existing use cases give today's readiness, the saved routine and the profile.

## 1. Goal
Make Today the home of the app: what to do today, how training is going, and body measurements, all computed locally.

## 2. Body measurements (data)
Table `body_measurements`:
```sql
CREATE TABLE IF NOT EXISTS `body_measurements` (
  `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  `type` TEXT NOT NULL,
  `value` REAL NOT NULL,
  `measuredAt` INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS `index_body_measurements_type_measuredAt` ON `body_measurements` (`type`, `measuredAt`);
```
- Entity must produce exactly this schema (column names, nullability, index name). Migration `MIGRATION_5_6` runs the two statements; register it with the existing migrations.
- Data enum `MeasurementTypeDb { WEIGHT, BODY_FAT, WAIST }` stored as TEXT; domain enum `MeasurementType` with unit (kg, %, cm); exhaustive `when` mappers in `data/mapper/` (never `valueOf`).
- Domain port `MeasurementRepository`: `observe(type): Flow<List<Measurement>>` (newest first), `observeLatestAll(): Flow<Map<MeasurementType, Measurement>>`, `add(type, value, at)`, `delete(id)`.
- Validation (domain, pure): weight 20-300 kg, body fat 2-70 %, waist 30-250 cm (constants). One decimal place stored as entered.

## 3. Domain helpers (pure, tested)
- `nextRoutineDay(routineDays, lastCompletedDayName)`: the day after the last completed one in routine order, wrapping; no history or unknown name -> first day.
- `weekProgress(workoutDates, today, goalPerWeek)`: days of the current week (Mon-Sun) with workout flags, count, goal.
- `goalStreakWeeks(workoutDates, today, goalPerWeek)`: consecutive COMPLETED weeks (not counting the current week unless it already meets the goal) with count >= goal.
- `measurementTrend(entries, today, days = 30)`: latest value, change vs the newest entry at least 30 days old (or the oldest entry if none), points for the sparkline (last 30 days).
- `buildInsights(...) : List<Insight>` (max 2, in priority order), each a sealed type rendered to text in presentation:
  1. Deload due: the last saved session was Red and today's assessment is Red -> "Two red flags in a row: your next session is a deload."
  2. Weekly goal met this week -> "Weekly goal reached: <n> of <goal> workouts."
  3. Best improver: exercise with the largest e1RM (or reps) increase over the last 28 days with at least 2 sessions and a gain > 0 -> "<Exercise> is up <x>% in 4 weeks."
  4. Streak >= 2 -> "<n> weeks in a row on target."
  5. No workout for 7+ days -> "It's been <n> days. A lighter session still counts."

## 4. Today screen (replaces the placeholder)
Scrollable, side gutter 20 dp, sections 24 dp apart:
1. **Header:** overline date ("Wednesday, 4 November"), title "Today".
2. **Readiness:** automatic (auto-readiness spec), never a prompt to evaluate. Compact `FlagCard`: headline in flag colour, one-line prescription, and a Caption with the signals used ("Resting HR +1.7%, last session RIR +0.5" / "Last session RIR -1.0, heart rate not connected" / "Not enough data yet, loads held"); `TextAction` "Details" -> Readiness. If Health Connect is not connected, a small `TextAction` "Connect heart rate" (lazy permission, user tap only).
3. **Up next** (`InkCard`): Caption "Up next" (#9C9C9C), day name 21 sp Bold white, exercise summary (2 lines, #C4C4C4), "<n> exercises, <m> sets"; a white pill button with Ink text "Start workout" (same start path as the routine preview sheet, incl. the Yellow default), and a `TextAction` in white "Choose another day" -> Routine tab. No routine: "No routine yet" + "Build one" -> Generate.
4. **This week:** section title "This week" + right Caption "<count> of <goal>"; 7 circles (32 dp) labelled M T W T F S S: done = Ink fill with white check, today = Ink outline, others Fill. Caption below: streak ("3 weeks in a row on target") or "Goal: <goal> workouts a week".
5. **Insights:** up to 2 rows, each a `StatusDotLine`-style row on an `AppCard` (dot Ink; Fatigued dot for the deload insight). Hidden if none.
6. **Workouts per week:** `AppCard`, title "Workouts per week", Caption "Last 8 weeks". New shared `BarChart` (Canvas, 160 dp): Ink bars radius 4 dp, current week Ink at 35% alpha (in progress), dashed goal line (TextSecondary) with the goal number at the right, x labels "d/M" of each week start (Caption), y labels 0 and max. `contentDescription` summarising.
7. **Body:** `AppCard` title "Body" + `TextAction` "All" -> Measurements screen. Weight row: latest "78.4 kg" (27 sp Bold) + change "−1.2 kg in 30 days" (TextSecondary; no colour, since up/down is not good/bad by itself) + `Sparkline` (Canvas 48 dp high, Ink 1.5 dp) + a 34 dp Fill "+" button opening the log sheet for weight. If body fat or waist have entries, a second line with their latest values. No entries: "Log your weight to see your trend." + "+".
8. **Recent personal bests:** title + up to 3 rows (last 14 days): exercise name, best set, date ("2 days ago"); tap -> Exercise progress. Hidden if none.
Empty first-run state: sections 1-3 always show; 4 shows the circles; others hidden or with their empty text. The screen must not crash or show "NaN" on a fresh install.

## 5. Measurements screen (from Today "All" and the Profile row "Body measurements", which becomes visible now)
- `ScreenHeader` "Body measurements".
- Three rows (Weight, Body fat, Waist): name 17 sp SemiBold, latest value + unit right, "+" button. Tap a row -> detail.
- **Log sheet** (`AutoFitSheet`): title "Log weight"; one numeric field (decimal keyboard) with unit suffix, prefilled with the latest value; validation message in Fatigued under the field; `PrimaryButton` "Save". Date = now (no backdating; future work).
- **Detail:** `LineChart` of all entries (oldest -> newest), latest + 30-day change stats, list of entries newest first with date; swipe to delete (reuse the swipe pattern, Fatigued background).

## 6. Tests (JVM)
- `nextRoutineDay`: after last day wraps to first; unknown name -> first; no history -> first.
- `weekProgress` / `goalStreakWeeks`: current week partial, streak broken by one short week, goal met this week counts.
- `measurementTrend`: no entries, one entry, entries spanning 30+ days, entries within 30 days only.
- Validation boundaries for each type.
- `buildInsights`: priority order and max 2; best-improver ignores exercises with one session; 7-day gap.
- Measurement mappers (all three enum values both ways).
- Room migration cannot be tested on the JVM here: state it in the report; the owner checks it on the emulator.

## 7. Verification and report
Build + unit tests, real results, do not commit. Report: migration SQL, exported schema check, files, decisions, anything hidden for empty data, test counts.

## 8. Owner emulator checklist (do NOT uninstall: the 5 -> 6 migration must run on your existing data)
1. Update the app over the old one: it opens on Today, old workouts/routine/profile still there (migration OK).
2. Readiness card shows the automatic flag and the signals used; Details opens Readiness.
3. Up next shows the day after your last completed one; Start workout starts it; "Choose another day" opens Routine.
4. This week circles match History; bar chart matches the number of workouts per week; goal line = your days a week.
5. Log weight 78.4, then 78.0: card shows 78.0 and the change; invalid value (5 kg) shows the validation message.
6. Measurements: add body fat and waist, open details, swipe-delete an entry.
7. Insights appear when their conditions hold (e.g. reach the weekly goal).
8. Recent PRs list opens the exercise progress chart.
9. Clear app data once AT THE END (fresh install state): Today shows sensible empty states, no crash, no "NaN".
