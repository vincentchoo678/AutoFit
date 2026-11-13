# Report: demo-mode (13 Nov 2026)

Debug builds only. No schema change, no AI change, no new dependency. Not committed.

## Changes
**Domain**
- `domain/readiness/ReadinessSignalOverride.kt` (new): `DemoSignals`, `DemoScenario` (Off / Green / Yellow / Red / Deload), `demoSignalsFor(scenario)`, port `ReadinessSignalOverride` (`None` default returns null), and `DemoScenarioController` (so ViewModels never touch the data-layer store).
- `AutoFitConstants`: demo baseline (7 x 60) and the per-scenario RHR / RIR delta / saved streak (59 / +0.5, 63 / -0.5, 66 / -1.5, Deload = Red + saved streak 1).
- `AssessReadinessUseCase`: optional last constructor parameter `override` (default `None`). When it returns signals they replace the RHR snapshot, last-session RIR delta and saved red streak; the same `EvaluateReadinessUseCase`, fusion and deload rule then run. Reasons get "(demo values)". With no override the code path is unchanged.
- `FinishWorkoutUseCase` and `SaveUnfinishedWorkoutUseCase`: optional `override`; while a scenario is active no readiness row is saved (workouts and sets still are).
- `domain/readiness/ScenarioPreview.kt` (new): pure `buildScenarioPreview` (real evaluator, then real `PrescribeOverloadUseCase` with the Workout screen's streak rule) and `LoadScenarioPreviewUseCase` (active routine's Up next day, first 3 strength exercises with history; hint text otherwise).

**Data / wiring**
- `data/settings/DemoScenarioStore.kt` (new): SharedPreferences store (`autofit_demo`) with an in-memory StateFlow, exhaustive key mappers, `DemoSignalOverride`, and `demoOverrideFor(debug, store)`.
- `AutoFitApplication`: `demoScenarioStore` is created only when `BuildConfig.DEBUG` (null in release); `readinessOverride` is `None` in release; passed to `assessReadiness`, `finishWorkout`, `saveUnfinishedWorkout`. `DebugRhrSeeder` and its card are untouched.

**UI**
- Settings: new "Demo mode" section (chips, the exact spec caption, "Scenario preview" table Green / Yellow / Red / Deload) in `presentation/settings/DemoModeSection.kt`; shown only when the store exists. `SettingsViewModel` / `Factory` take two optional debug-only dependencies; `AutoFitNavHost` passes them.
- `presentation/common/DemoBanner.kt`: `LocalDemoLabel` + thin "Demo mode: <Scenario>" line (Fatigued colour, no fill) at the top of Today, Readiness and Workout. Provided in `MainActivity` from the store (null in release).
- Switching re-assesses: Today and Readiness already re-run the assessment on resume (`LifecycleResumeEffect`), no change needed.

**Tests** (`app/src/test/.../domain/readiness/DemoModeTest.kt`, 13 tests): each scenario (level, deviation sign, `consecutiveReds`, `isDeload` only for Deload, "(demo values)"); `None` and Off give a result identical to no override; Finish and SaveUnfinished save no row when active and save as before when not; preview ordering Green > Yellow >= Red > Deload with Deload reps reduced; release wiring.

## Verification (real output, filtered)
- `assembleDebug`, `assembleRelease` (R8 on), `testDebugUnitTest`, `assembleDebugAndroidTest`: BUILD SUCCESSFUL.
- Unit tests: 1,052 tests (1,039 before + 13), 0 failures, 0 errors, 0 skipped.
- Instrumented on emulator-5554 (debug + androidTest APK via `adb install -r`, `am instrument`, no `connected*`): OK (93 tests). NFR-01 still passes (overall p95 3.347 ms, budget 50 ms).
- APK sizes: debug 22.79 MB, release (unsigned) 2.55 MB.
- Release wiring test type: a unit test on the factory function `demoOverrideFor(debug = false)` (returns `None`, never creates the store).

## Choices beyond / different from the spec
1. **Second readiness save site.** `SaveUnfinishedWorkoutUseCase` ("Save it" for an old unfinished workout) also writes a readiness row, which the spec did not mention. I guarded it the same way, plus tests; otherwise demo values could have entered `readiness_history`.
2. **Deload sets.** The spec says the Deload column shows "sets" and that Deload sets/reps are reduced. The existing maths (documented decision, CLAUDE.md section 4) cuts load -20 % and reps x0.7 but never the set count, and I did not change it. The table shows weight x reps, with a note that sets stay as planned; the test asserts the reps reduction only.
3. **Layering.** A `DemoScenarioController` interface in domain was added so the Settings ViewModel depends on a domain port, not the data-layer store.
4. **Preview inputs** mirror `WorkoutViewModel.buildStateFor` (saved log with the streak replaced by the scenario's, barbell `LoadableSettings`, simplified mode, `hasRealSignal = true`). They are a copy of that wiring, so if the Workout screen's inputs change the preview needs the same change.
5. While a scenario is active the Assessment has no `lastSessionDate` / `lastSessionName` (demo values are not tied to a real session).
6. The preview card is loaded once when Settings opens (it shows all four scenarios, so it does not depend on the chosen chip).

## Not verified
- The owner checklist (spec section 5) was not done: no UI interaction on the emulator, so the banner layout, the preview table's look at phone width, and the end-to-end "finish a workout in Red, then Off: no new readiness row" flow are covered by unit tests only.
- The release build was compiled but not run; that the Demo mode section is absent in a release install is by construction (store is null) and not checked on a device.
- The preview numbers were not compared against a live Workout screen (needs an active routine with history on the emulator).
