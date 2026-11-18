# Spec: check-in-access (answer the check-in from Today, and a Settings switch to stop being asked)

Run order: **6b** (right after `check-in`; **commit `check-in` first**, this spec builds on its store, sheet and chips).
`/implement-spec docs/check-in-access-spec.md`. Report to `docs/reports/check-in-access-report.md`.
Schema change: **no** (SharedPreferences only; no Room change, no migration). No AI change. Owner request 18 Nov 10:35.

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change; `domain/` stays pure Kotlin; nothing in `data/ai/`.
- Never weaken or delete existing tests; if an existing test asserts behaviour this spec changes, STOP and list it first.
- Never a Gradle `connected*` task; install nothing on an emulator. Never change model strings; never read `local.properties`.
- Plan first. Names below come from a code read on 18 Nov (the uncommitted `check-in` work in the tree).

## 1. Why
The check-in sheet only appears when a workout starts. The owner wants to answer earlier (morning, away from the gym) and to be able
to stop being asked at all. An answer at the END of a workout was considered and rejected: it cannot change today's weights and it
duplicates logged RIR / the effort tap (see the chat of 18 Nov). Do not add it.

## 2. What to build
### 2.1 Answer from the Today card (`TodayScreen.kt`, `TodayViewModel.kt`)
- In `ReadinessSection`, below the existing line and above "See details", show the same three chips as the Readiness screen
  (`CheckInChips`, `common/ui/CheckInSheet.kt`) with the caption "How do you feel today?". Selected = today's answer.
- Shown only when it can be edited, with the SAME rule as the Readiness screen (`canEditCheckIn`): a `CheckInStore` is present, no
  Demo scenario is active, no finished readiness row for today, and the Settings switch below is not needed for this (see 2.2).
  Extract the rule into one pure function used by both view models (e.g. `canEditCheckInToday(storePresent, isDemo, finishedToday)`),
  do not copy it.
- Tapping a chip: `checkInStore.set(today, answer)` then `refresh()` (re-assesses; the card headline and prescription update at once).
  Tapping the selected chip again does nothing (no un-answer; Skip stays a sheet-only action).
- `TodayViewModel` gets an optional `checkInStore` (default null / `NoCheckInStore`, so existing tests and fakes compile) and
  `canEditCheckIn` in `TodayUiState`; `AutoFitNavHost` passes `application.checkInStore`.
- The chips row sits inside the card whose whole area is clickable (readiness-screen-refresh): chip taps must not also open Readiness.
  TalkBack: each chip announces "Fresh, selected" / "A bit tired" / "Run down"; the card's merged description stays as is.
- Font scale 1.3: chips wrap to a second line instead of clipping.

### 2.2 Settings switch "Ask how I feel before workouts" (`SettingsScreen.kt`, settings repository)
- New `AppSettings.askCheckIn: Boolean = true` (default ON, so behaviour after upgrade is unchanged), key `ask_check_in` in
  `SharedPreferencesSettingsRepository`, setter `setAskCheckIn(enabled)` on `SettingsRepository`; update `FakeSettings`.
- Placed next to "Automatic warm-up sets" with the same switch style. Label "Ask how I feel before workouts", helper text
  "A quick tap before you start. Turn off to skip it. You can still answer from Today or Readiness."
- OFF means ONLY that the sheet at workout start never appears. Today and Readiness still offer the chips, and an answer given there
  still counts for that day.
- `WorkoutViewModel.init`: the sheet condition gains `settings.askCheckIn`. It stays hidden when resuming, in Demo mode, and when
  already asked today. When the sheet is not shown because of the switch, do NOT mark the day as asked (a later chip tap must still work).
- The switch never changes stored data, readiness maths or what is saved.

## 3. Tests
- Pure `canEditCheckInToday`: all 8 combinations of (store, demo, finishedToday).
- `TodayViewModel`: chip tap stores today's answer and re-assesses (Red answer -> level Red, prescription text changes); not editable
  in Demo; not editable once today's row exists; tapping the already selected answer does not write again.
- `WorkoutViewModel`: `askCheckIn = false` -> no sheet, day not marked asked, the workout opens with today's stored answer if there
  is one; `askCheckIn = true` -> unchanged from the `check-in` tests.
- Settings: default true, persists, `FakeSettings` updated; existing settings tests unchanged.

## 4. Owner emulator checklist (emulator-5556 / AutoFit_Fresh only; find it with `adb -s <serial> emu avd name`)
1. Today (demo off, no workout finished today, use the clock-tomorrow trick if needed): the readiness card shows "How do you feel
   today?" with three chips. Tap "Run down": the card turns Red and the prescription text changes; tapping the card body still opens
   Readiness, tapping a chip does not.
2. Readiness shows "You said: run down" and the same chip selected. Change to "Fresh" there: Today follows.
3. Start a workout: no sheet (already answered). Discard.
4. Settings -> turn "Ask how I feel before workouts" OFF. Next day (clock): Start workout opens straight away, no sheet. Today still
   shows the chips; answer "A bit tired" there, start the workout: weights reflect Yellow.
5. Demo Green: no chips on Today. Clear the demo. Finish a workout: the chips disappear from Today for that day.
6. Switch ON again: the sheet returns on the next new day. Font scale 1.3 and dark/light theme.
