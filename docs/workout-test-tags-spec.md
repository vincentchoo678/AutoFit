# Spec: workout-test-tags (stable ids for automated UI tests; no visible change)

Queue row: 8 (runs first tonight). Owner decision: 22 Nov (pipeline plan). `/ship-spec docs/workout-test-tags-spec.md`.
Report: `docs/reports/workout-test-tags-report.md`. Schema change: no. AI change: no. plan-review: no.

## 0. Ground rules
CLAUDE.md applies. Presentation only. No visible, behavioural or layout change: only `Modifier.testTag(...)` and one semantics
flag. If a composable needs restructuring to take a tag, STOP and list it.

## 1. Why
Maestro flows tap set rows by screen coordinates (63 % / 71 % / 79 % of a 1080×2400 screen), which breaks on any layout or device
change. Compose test tags exposed as Android resource ids let Maestro use `id:` selectors and the androidTests use `onNodeWithTag`.

## 2. Rule
- At the app root (where `setContent` hosts the NavHost) set `Modifier.semantics { testTagsAsResourceId = true }` once.
- Tag naming: `screen_element[_index]`, lower_snake_case, indexes 1-based, defined as `const val`s in one file
  `presentation/common/TestTags.kt` (object `TestTags`, functions for indexed tags like `setWeight(exercise, set)`).
- Tag at least:
  - Workout: each exercise card `workout_ex_<i>`, its reason line `workout_ex_<i>_reason`, callout `workout_ex_<i>_callout`,
    set row `workout_ex_<i>_set_<n>`, weight field `…_kg`, reps field `…_reps`, RIR field `…_rir`, effort chips `…_effort_<easy|good|hard>`,
    tick `…_done`; header readiness line `workout_readiness_line`; Finish button `workout_finish`; Add exercises `workout_add`.
  - Check-in sheet chips `checkin_fresh`, `checkin_tired`, `checkin_rundown`; Today chips with the same names prefixed `today_`.
  - Today: readiness card `today_readiness`, its headline `today_readiness_headline`, Up next card `today_upnext`,
    Start buttons `today_start_upnext`, `today_start_empty`.
  - Readiness screen: headline `readiness_headline`, deload card `readiness_deload_card`, primary button `readiness_primary`.
  - Bottom navigation items `nav_today`, `nav_routines`, `nav_history`, `nav_progress`, `nav_profile` (match the real tab names).
  - Profile edit: experience options `profile_level_<new|some|returning|consistent>`, Save `profile_save`.
  - Settings: Demo mode options `demo_<off|green|yellow|red|deload>` (debug only), Show RIR switch `settings_show_rir`.
- Also tag the set-row tick buttons per set number, the number keypad keys and the Finish sheet buttons (`finish_sheet_*`).
- Update the two existing flows (`maestro/beginner-red-hold.yaml`, `maestro/why-this-weight.yaml`) to use `id:` selectors
  instead of point taps; they must still pass. This folds in `docs/why-this-weight-followup-spec.md` (owner approved 22 Nov):
  beginner-red-hold currently FAILS at "How did that feel?" because the two-line reason line moved the set rows. Keep its
  existing assertions (the reason assertion is already `.*you're not feeling your best today.*`). No behaviour change.
- Before the first Maestro run: if the emulator shows an open workout, press Back, then Discard.

## 3. Expected numbers (JVM tests)
- `TestTagsTest`: indexed tag functions produce the documented strings; all tag constants are unique.

## 4. End-to-end test (androidTest)
Extend `SmokeTest` (or a new `TestTagsSmokeTest`): open a workout with one exercise and assert `onNodeWithTag("workout_ex_1_set_1_kg")`,
`…_done` and `workout_readiness_line` exist; Today: `today_readiness_headline` exists.

## 5. Owner checklist (→ Maestro)
Run both existing flows after the change: they pass with zero `point:` taps left (grep the YAML).

## 5b. Screens that show this behaviour
Workout, Today, check-in sheet, Readiness, Profile edit, Settings (demo), bottom navigation.

## 5c. Must NOT show
Any visible change: Roborazzi/visual comparison not available yet, so the reviewer checks the diff contains only testTag/semantics lines.

## 6. Docs
`docs/test-plan.md` (one paragraph: tag naming and where they live). CLAUDE.md §6 one line: "New interactive UI gets a TestTags id".

## 7. Report impact
Ch 5 testing: stable selectors for automated UI tests (one sentence + count of tags).
