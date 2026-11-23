# AutoFit test plan

Version 1.0, 13 Nov 2026. Owner: the student. Build under test: AutoFit 1.0.0 (debug unless a case says release).
Fill in **Result** (Pass / Fail / Blocked), the **Date** and a **Note** (what you saw if it failed). Never use a Gradle `connected*` task;
install with `adb install -r`.

## 1. Test levels and where the evidence is

| Level | What | How | Evidence |
|---|---|---|---|
| Unit (JVM) | Domain maths, readiness, overload, guardrails, payload pruning, parsers, mappers, ViewModels with fakes | `.\gradlew.bat testDebugUnitTest` (1,121 tests) | `docs/reports/test-inventory.md`, coverage after ai-evaluation |
| Instrumented | Room migrations 1 -> 13, DAO / SQL rules, import rules, Compose UI smoke, NFR-01 maths timing, DB query timing | `adb shell am instrument -w com.autofit.test/androidx.test.runner.AndroidJUnitRunner` (116 tests) | same |
| Non-functional | NFR-01 to NFR-05, tokens, performance, offline | tests + scripts | `docs/reports/nfr-evidence.md`, `perf-results*.md` |
| Security | Source and release-APK audit | final-audit | `docs/reports/security-audit.md` |
| AI evaluation | 12 profiles x 3 generations through the real pipeline | Settings -> Debug -> Run AI evaluation | `docs/reports/ai-eval-<date>*.{csv,md}` |
| Robustness | Random UI stress | `scripts\monkey-check.ps1` (second emulator only) | `docs/reports/monkey-<seed>.txt` |
| Manual system tests | Sections 2-6 below | this document | this document |
| Visual regression (JVM) | 17 screens x light/dark = 34 Roborazzi screenshots from fake state | part of `testDebugUnitTest` | `app/src/test/screenshots/` |

**Stable UI selectors.** Interactive UI carries a Compose test tag, named `screen_element[_index]` in lower_snake_case with
1-based indexes (for example `workout_ex_1_set_2_kg`, `today_start_empty`, `nav_profile`). All tags are defined in one file,
`presentation/common/TestTags.kt` (object `TestTags`). `MainActivity` sets `testTagsAsResourceId` once at the root, so the tags
are Android resource ids: Maestro flows use `id:` selectors (no screen-coordinate taps) and androidTests use `onNodeWithTag`.
A tag changes no behaviour or layout. Where a card merges its children for TalkBack (the Today readiness card), the inner tag
is only reachable with `useUnmergedTree = true`.

**Visual regression (Roborazzi, 23 Nov).** `app/src/test/java/com/autofit/screenshots/` renders key screens on the JVM
(Robolectric native graphics, `en-rUS-w411dp-h891dp-xxhdpi`, light and `+night`) from fake state only: no database, no network, no
AI. Screens: Today (Green / Yellow / Red / deload / no data), Readiness (Green, Red from the check-in, beginner hold), Workout
exercise card (reason line, expanded "Based on", beginner), Summary, History list, Progress chart, Routine editor, Settings, How the
AI is used. Workout and Routine editor use the real ViewModels with the JVM fakes; the Workout capture is the exercise card only,
because the header shows a live elapsed-time clock. The recorded PNGs in `app/src/test/screenshots/` are committed.
`gradle.properties` sets `roborazzi.test.verify=true`, so `testDebugUnitTest` compares every image and fails on a change; the diff
goes to `app/build/outputs/roborazzi/`. After an intended UI change, re-record and commit the new PNGs:
`.\gradlew.bat recordRoborazziDebug` (look at the changed images before committing).

**Automated smoke suite** (`maestro test maestro --include-tags smoke`, run by `scripts\regression.ps1`; AutoFit_Fresh only, no AI
calls; see `maestro/README.md`). Full suite about 27 min, accepted by the owner on 23 Nov (the 15 min target was waived); per-spec
runs use only the affected flows and the full suite runs once at the end of the day.

| Flow | Area | What it checks |
|---|---|---|
| `smoke-today` | today | Readiness card and Up next (or empty state) |
| `smoke-readiness-matrix` | readiness | Demo Green / Yellow / Red / deload: Today and Readiness headlines per scenario |
| `smoke-workout-log-finish` | workout | Start empty, add a machine exercise, log 3 sets, finish, summary shown |
| `smoke-history` | history | The finished session appears in History with its sets |
| `smoke-progress` | progress | Chart renders, range chips 1M / 3M switch |
| `smoke-routine-editor` | routine | Add an exercise, reorder, remove it (net no change) |
| `smoke-swap-offline` | swap | Airplane mode, local candidate list, pick one, no network or AI state |
| `smoke-settings` | settings | Dark mode, Show RIR, weight step, each restored |
| `smoke-checkin` | checkin | Sheet appears before a workout; Settings switch to stop asking works and is restored |
| `smoke-beginner-no-jargon` | profile | Beginner workout never shows "RIR", "e1RM", "baseline" |
| `smoke-rotation` | workout | Rotation does not crash or lose the workout (the typed, unticked value is reset; see R01) |
| `smoke-plates` | plates | Barbell exercise opens the plates sheet with a loadable weight |

## 2. Compatibility

Create the emulators in Device Manager (Create Virtual Device). Install the debug APK with
`$env:ANDROID_SERIAL="<name>"; adb install app\build\outputs\apk\debug\app-debug.apk`.

| ID | Device / setting | Steps | Expected | Result | Date | Note |
|---|---|---|---|---|---|---|
| C01 | **API 26 (Android 8.0)**, Pixel 4 size | Install, set up a profile, open Readiness, build a routine (Build my own), log and finish a workout, open History and a progress chart | No crash anywhere. Health Connect is not available on Android 8 (it needs Android 9 or later): Readiness shows effort-only / "not enough data" and never blocks (CLAUDE.md rule 5) | | | |
| C02 | API 26 | Start a workout, tick a set so the rest timer runs, lock the screen | Rest notification shows (no runtime notification permission before Android 13) | | | |
| C03 | **API 30 (Android 11)** | Same flow as C01 | No crash; same behaviour | | | |
| C04 | **Small phone** (e.g. 4.65" 720x1280, about 360 dp wide) | Open Today, Routine (with folders), Workout, Summary, History, Progress, Settings, Import | Nothing clipped or overlapping; the stats row on Progress stays on one line; buttons reachable | | | |
| C05 | Font size: `adb shell settings put system font_scale 1.3` | Repeat C04's screens | Text grows; no text cut off mid-word in buttons or cards; reset with `font_scale 1.0` | | | |
| C06 | Font size 2.0 (largest) | Today, Workout, Routine | Usable; record any screen where something overlaps (a limitation, not necessarily a fix) | | | |
| C07 | Dark and light theme | Settings -> Appearance, each main screen | Both readable; green "done" items visible in both | | | |
| C08 | Landscape | Rotate on Today, Workout, History | Content scrolls; nothing is lost (see R01 for data) | | | |

## 3. Robustness and state

| ID | Scenario | Steps | Expected | Result | Date | Note |
|---|---|---|---|---|---|---|
| R01 | Rotation mid-workout | Start a workout, type a weight without ticking, tick one set, rotate twice | Ticked set kept; rest timer still running; typed value kept or clearly reset (record which) | | | |
| R02 | Process death mid-workout | Start a workout, tick 2 sets, press Home, run `adb shell am kill com.autofit`, reopen the app | Today shows the unfinished-workout card; Resume restores the 2 ticked sets | | | |
| R03 | "Don't keep activities" | Developer options -> Don't keep activities ON; start a workout, open another app, come back; repeat on Generate and Import | No crash; state restored; turn the option OFF afterwards | | | |
| R04 | Notification permission denied | Fresh install on the second emulator; deny the notification prompt at the first rest | Rest timer still works in the app; Settings shows "Notifications off" with "Open notification settings" | | | |
| R05 | Health Connect permission revoked | Grant HC on Readiness, then revoke it in system settings, reopen Readiness | Degrades to effort-only, no crash (already passed 4 Nov with the seeder; re-check once) | | | |
| R06 | Duplicate import | Import the same Strong CSV twice | Second import reports duplicates skipped; History count unchanged | | | |
| R07 | Network lost mid-generation | Start Generate, switch airplane mode on within 2 s | Friendly network error; current routine untouched; no half-saved routine | | | |
| R08 | Back during generation | Start Generate, press Back immediately | Returns without saving anything; no crash (the call may still finish and be billed: known limitation) | | | |
| R09 | Time zone change | Finish a workout, change the emulator time zone by +8 h, open Today and History | No crash; workout still listed (record if the day shifts) | | | |
| R10 | Monkey, seed A and seed B | Second emulator, airplane mode on: `scripts\monkey-check.ps1 -Seed <n>` | "No crash or ANR" for both seeds | | | |

## 4. Accessibility

| ID | Check | Steps | Expected | Result | Date | Note |
|---|---|---|---|---|---|---|
| A01 | TalkBack: one full workout | Settings -> Accessibility -> TalkBack ON; from Today start a workout, enter a weight, tick a set, finish | Every control is announced with a meaningful label (tick, swap, rest, finish); no unlabeled "button" | | | |
| A02 | TalkBack: routine and pick screen | Routine tab, open a folder, the history pick screen | Folder headers announce name and count; pick cards announce "selected, day n" | | | |
| A03 | Touch targets | Accessibility Scanner (Play Store image) or visual check on Workout and Routine | Interactive items at least 48 dp; record any flagged item | | | |
| A04 | Contrast | Covered by `ThemeTest` (text 4.5:1, Done/OnDone 3:1, both themes) | Tests pass | | | |
| A05 | Reduced motion | Developer options -> Animator duration scale OFF; finish a workout; generate a routine | Completion animation skipped; generation shows static bars, progress bar still moves | | | |
| A06 | Lint accessibility warnings | `.\gradlew.bat lintDebug`, open the HTML report, Accessibility category | Listed in the report; none blocks use | | | |

## 5. Release build (second emulator only, never emulator-5554)

| ID | Scenario | Steps | Expected | Result | Date | Note |
|---|---|---|---|---|---|---|
| L01 | Install signed release | Build -> Generate Signed APK (keystore outside the project) -> `adb install app\release\app-release.apk` | Installs and opens | | | |
| L02 | AI after R8 | Profile -> Generate with AI; then one swap in a workout | Routine and swap work (R8 keep rules intact) | | | |
| L03 | Room after R8 | Log and finish a workout, open History and a progress chart, create a folder | All work, no crash | | | |
| L04 | No debug features | Settings | No Debug section, no Demo mode, no Export AI usage | | | |
| L05 | Release performance | Import the CSV on this emulator, run `scripts\perf-check.ps1` (save the old results file first) | Numbers recorded next to the debug ones | | | |

## 6. Core functional regression (quick, before the demo and after the freeze)

| ID | Flow | Expected | Result | Date | Note |
|---|---|---|---|---|---|
| F01 | Demo mode Green / Yellow / Red / Deload on the same exercise | Weight up / same or +1 rep / about -15 % / lighter with reps x0.7; preview table matches | | | |
| F02 | Generate with AI (each experience level once) | Valid routine, correct day count, "Make active?" prompt | | | |
| F03 | Swap: cached and uncached | Cached one instant; uncached from the candidate list | | | |
| F04 | Beginner mode (NEW) | No RIR shown; Easy / Good / Hard after the last set | | | |
| F05 | Build from history | Days match the picked workouts; targets from history | | | |
| F06 | Folders and drag | Move with drag and with the menu; Undo works | | | |
| F07 | Edit a finished workout | Changes saved; readiness history unchanged | | | |
| F08 | Remove an exercise mid-workout + Update routine | Routine day updated only on "Update routine" | | | |

## 7. Known limitations (not defects)
See `docs/PROJECT_STATE.md` section 8. Record any new one found during these tests there, with the test ID.
