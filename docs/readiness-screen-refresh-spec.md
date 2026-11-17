# Spec: readiness-screen-refresh (Readiness becomes a proper sub-screen)

Run order: **UI-3** (owner findings 17 Nov 23:08; run after `readiness-history` is committed, before `long-break`).
`/implement-spec docs/readiness-screen-refresh-spec.md`. Report to `docs/reports/readiness-screen-refresh-report.md`.
Schema change: **no**. UI only: no readiness maths, nothing saved differently.

## 0. Ground rules (CLAUDE.md applies in full)
- Smallest change; `domain/` stays pure Kotlin; nothing in `data/ai/`.
- Never weaken or delete existing tests; if an existing test asserts behaviour this spec changes, STOP and list it first.
  Exception approved now: `SmokeTest.readiness_showsTheFlagHeadline_andABasedOnRow` may drop the removed `onOpenProfile = {}` argument
  and add `onBack = {}` (signature change only; its two assertions stay).
- Never a Gradle `connected*` task; install nothing on an emulator. Never change model strings; never read `local.properties`.
- Plan first. Names below come from a code read on 17 Nov (after commit `c430602`).

## 1. Why
The Readiness screen predates the bottom navigation: it has a "Profile" text action (Profile is now a tab) and no back arrow, though it
is only ever opened from Today ("Details") or Profile hub (Health Connect). It also says the same thing three times: the state card
("ready for more load"), the stats row (-1.7 % / +0.5 / 60) and the "Based on" card (the same three numbers, explained). The owner
could not tell how to reach it or why "Recent readiness" was empty (the workout was finished in Demo mode, which is correctly not saved).

## 2. What to build
### 2.1 Top bar (`ReadinessScreen.kt`, `AutoFitNavHost.kt` READINESS route)
- `BackTopAppBar(title = "Readiness", onBack = ...)` from `presentation/common/BackTopAppBar.kt`; system back does the same.
  Route passes `onBack = { navController.popBackStack() }`. Remove `onOpenProfile` from `ReadinessScreen`, `ReadinessContent`,
  the route and the preview.
- The date overline ("Tuesday, 17 November") moves under the bar as a small caption; `ScreenHeader` and the "Profile" action go.
- `DemoBanner()` stays first, above the content.

### 2.2 One result card instead of three
Order on the screen: Demo banner, [Health Connect card if shown], **state card**, deload card (if deload), **Based on**, primary button,
Health Connect status line, Recent readiness, Demo tools (debug).
- State card (`StateCard`) gains the prescription as its second line, using the existing `prescriptionHeadline(level, consecutiveReds)`
  (the same text Today shows: "Increase load"). Remove the separate `PrescriptionCard` and the `StatsRow`.
- "Based on" keeps its rows (they already carry the numbers and the 7-day baseline). Simplified mode wording unchanged (no "RIR").
- Keep the Health Connect card where it is (top) and unchanged: Profile hub opens this screen for exactly that.

### 2.3 Recent readiness empty state
- No rows and a Demo scenario is active: "Demo mode results are not saved, so they do not appear here."
- No rows otherwise: unchanged ("...after your first workout.").
  Use the existing demo override flag the screen already reads for `DemoBanner` (do not add a new source of truth).

### 2.4 Today card (`TodayScreen.kt`, `ReadinessSection`)
- The whole readiness `FlagCard` is clickable and opens Readiness (merged TalkBack: "<headline>, <prescription>. Opens readiness
  details."). Rename the "Details" action to "See details". "Connect heart rate" stays and still works on its own.

## 3. Tests
- Pure: the empty-state text chooser (demo on/off, rows present).
- Update `SmokeTest` signature only (see 0). If a JVM test referenced `StatsRow`/`PrescriptionCard`, STOP and list it.

## 4. Owner emulator checklist
emulator-5554 (look only) and emulator-5556:
1. Today -> tap anywhere on the readiness card: Readiness opens with a back arrow and title, no "Profile". Back arrow and system back
   return to Today.
2. Profile tab -> Health Connect: same screen, back returns to Profile.
3. State card shows "Fully recovered" and "Increase load"; no separate prescription card and no -1.7 % / +0.5 / 60 row; "Based on" still
   shows both reasons with numbers.
4. 5556 in Demo Green with no saved days: Recent readiness says demo results are not saved. Clear the demo: the old sentence returns.
5. 5554: Recent readiness rows still listed. Dark and light theme, font scale 1.3.
