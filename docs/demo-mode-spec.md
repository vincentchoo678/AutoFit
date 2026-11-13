# demo-mode spec (debug builds only)

Goal: show the supervisor and examiners the autoregulation live: pick Green, Yellow, Red or Deload and see the SAME workout prescribed
differently, with the real local maths. **No schema change, no AI change, no new dependency.** CLAUDE.md applies in full.
Debug builds only: nothing of this is reachable in a release build.

## 1. How it works (the demo swaps the INPUTS, the real maths runs)
- New domain port `ReadinessSignalOverride` (`domain/readiness/`): `fun current(): DemoSignals?` where
  `DemoSignals(todayRhr: Int, baseline: List<Int>, rirDelta: Float, savedRedStreak: Int, label: String)`. Default implementation returns null.
- `AssessReadinessUseCase` takes it as an optional constructor parameter (default: always null). When it returns signals, they replace the
  RHR snapshot, the last-session RIR delta and the saved red streak; everything after that (`EvaluateReadinessUseCase`, fusion, deload rule)
  is unchanged. When it returns null, behaviour is byte-for-byte the current one.
- Scenarios (constants in `AutoFitConstants`, baseline 7 x 60 bpm):
  | Scenario | Today RHR | RIR delta | Saved red streak | Expected result |
  |---|---|---|---|---|
  | Green | 59 (-1.7 %) | +0.5 | 0 | GREEN, normal progression |
  | Yellow | 63 (+5 %) | -0.5 | 0 | YELLOW, maintain / +1 rep |
  | Red | 66 (+10 %) | -1.5 | 0 | RED, -15 % load |
  | Deload | 66 (+10 %) | -1.5 | 1 | RED with 2 consecutive reds, deload (-20 % load, 70 % volume) |
- `FinishWorkoutUseCase`: while a scenario is active, do NOT save a readiness row (demo values must never enter `readiness_history`).
  Workouts and sets are saved normally.
- Data layer: `DemoScenarioStore` on SharedPreferences (key in the debug settings), and the override implementation that maps the stored
  scenario to `DemoSignals`. `AutoFitApplication` passes it ONLY when `BuildConfig.DEBUG`; release passes nothing (default null).
  Do not touch the existing `DebugRhrSeeder` / Health Connect debug card.

## 2. UI (debug only)
- Settings -> new "Demo mode" section (debug only, next to the existing Debug section): chips **Off / Green / Yellow / Red / Deload**,
  caption "Replaces heart-rate and effort signals with sample values. The real AutoFit maths runs on them. Nothing is saved to readiness history."
- **Scenario preview** card in the same section (the demo's centrepiece): for the active routine's "Up next" day, the first 3 strength
  exercises with history, a 4-column table Green / Yellow / Red / Deload showing each one's prescribed weight x reps (and sets for Deload),
  computed with the existing prescription use case for each level. No AI. If there is no active routine or no history: a one-line hint.
- A thin banner "Demo mode: <Scenario>" (Fatigued-coloured text on the surface, not a full-colour block) at the top of Today, Readiness and
  Workout while a scenario is active, so demo data is never mistaken for real data. The "Based on" reasons read normally from the demo numbers,
  with "(demo values)" appended.
- Switching scenario re-assesses immediately (Today and Readiness pick it up on resume/open).

## 3. Tests (JVM, with fakes)
- `AssessReadinessUseCase` with each scenario: expected level, deviation sign, `consecutiveReds` and `isDeload` (Deload only).
- Null override: identical result to today's behaviour for the existing test inputs (reuse an existing test case).
- `FinishWorkoutUseCase`: active scenario -> no readiness save; no scenario -> saved as before.
- Scenario preview builder (pure): for a fixed history, Green weight > Yellow weight >= Red weight > Deload weight, Deload sets/reps reduced.
- Override wiring: the release path passes no override (a small test on the factory function, or a code-level assertion; say which in the report).

## 4. Verification and report
`assembleDebug`, `assembleRelease`, `testDebugUnitTest`, `assembleDebugAndroidTest`; instrumented via `adb install -r` + `am instrument`
(NEVER a Gradle `connected*` task). Report `docs/reports/demo-mode-report.md`. Do not commit.

## 5. Owner emulator checklist
1. Settings -> Demo mode -> Green. Today shows the banner and a Green readiness; start Up next: the first exercise's target goes up.
2. Back out (discard), switch to Red: same exercise about 15 % lighter; Deload: lighter still and fewer reps; Yellow: same weight or +1 rep.
3. The Scenario preview table shows those same four numbers side by side.
4. Finish one workout in Red, then set Off: readiness history did not get a new row; your real readiness is back.
5. A release build (second emulator) has no Demo mode section.
