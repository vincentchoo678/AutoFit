# Debug-only Health Connect RHR seeder report

Status: implemented, not committed, not run on an emulator.

## Verification (real output)
- `.\gradlew.bat assembleDebug --console=plain` -> `BUILD SUCCESSFUL`.
- `.\gradlew.bat testDebugUnitTest --console=plain` -> `BUILD SUCCESSFUL`.
- Tests, counted from `app/build/test-results/testDebugUnitTest/*.xml`: **233 run, 0 failures, 0 errors** (228 before, plus 5 new in `DebugRhrSeederPlanTest`).
- Manifest check (merged outputs):
  - Debug (`merged_manifests/debug/processDebugManifest`): contains `WRITE_RESTING_HEART_RATE` once.
  - Release (`.\gradlew.bat processReleaseMainManifest`, BUILD SUCCESSFUL): 0 occurrences of `WRITE_RESTING_HEART_RATE`, 1 of `READ_RESTING_HEART_RATE`. I checked the manifest only; I did not build a release APK.
- `domain/` is unchanged. No dependency or schema change.

## What was added
- `app/src/debug/AndroidManifest.xml` (new): declares only `android.permission.health.WRITE_RESTING_HEART_RATE`; it merges into debug builds only.
- `data/healthconnect/DebugRhrSeeder.kt` (new):
  - `buildSeedPlan(today, now, zone, todayBpm)`: pure function producing the 8 readings.
  - `DebugRhrSeeder.seed(todayBpm)`: deletes this app's RHR records from `startOfToday - 8 days` to now, then inserts the plan. Returns "Seeded 8 readings".
  - `DebugRhrSeeder.clear()`: same delete only. Returns "Cleared test data".
  - `hasWritePermission()` and `WRITE_PERMISSION`.
  - Every call catches its exceptions and returns a friendly `SeedResult.Failure`; Health Connect missing returns a "not available" message. Nothing throws.
- `AutoFitApplication.kt`: `debugRhrSeeder` (lazy, no start-up cost).
- `ReadinessScreen.kt`:
  - `ReadinessContent` gained an optional `debugContent` slot at the bottom. It is null in release, so nothing is composed.
  - The stateful `ReadinessScreen` fills the slot only when `BuildConfig.DEBUG`.
  - `DebugSeederHost` (stateful) and `DebugSeederCard` (stateless, with a `@Preview`).
  - The card, titled "Test data (debug)", has buttons "Green: today 61 bpm (+1.7%)", "Yellow: today 63 bpm (+5%)", "Red: today 65 bpm (+8.3%)" and "Clear", plus a result line.
  - When Health Connect is not installed or needs an update, the buttons are disabled with a caption.

## How the read path was matched (item 5; the query is unchanged)
`HealthConnectManager.getRhrSnapshot()` reads:
- baseline = records with `time` in `[startOfToday - 7 days, startOfToday)`, grouped per local date and averaged per day;
- today = records with `time` in `[startOfToday, now]`, taking the latest.

Seeded timestamps fit this:
- One reading per day for D-7..D-1 at 09:00 local, 60 bpm each. All 7 fall inside the baseline window, giving a baseline of 60.
- Today's reading is 09:00 local, but clamped into `[startOfToday, now]`. Before 09:00 it is `now - 1 min`, and in the first minute after midnight it is `startOfToday`. A future 09:00 would be missed by the "today" window and may be rejected by Health Connect.
- 61 / 63 / 65 bpm against 60 give +1.7% / +5.0% / +8.3%, which `classifyRhrDeviation` classifies as GREEN / YELLOW / RED.
- Verified by `DebugRhrSeederPlanTest`: 8 readings; baseline dates D-7..D-1 at 09:00 and inside the window; today after 09:00, before 09:00 and just after midnight.

## Permission flow
The write permission is requested only on tapping a debug button. The card uses the same Health Connect permission contract as the Connect button, asking for read plus write together. The tapped action is held as pending and runs once the write permission is granted; if it is denied, the result line says "Write permission not granted." After a seed or clear, `viewModel.onPermissionRequestHandled()` refreshes availability. The screen does not auto-evaluate: tap Evaluate or Re-evaluate to see the result.

## Choices to know about
- **Layering.** The debug card is not routed through `ReadinessViewModel`. ViewModels may depend only on domain interfaces and `domain/` must not change, so the card gets the seeder from `AutoFitApplication` and keeps its state locally in the composable. This keeps debug state out of `ReadinessUiState`. `ReadinessScreen` already imports `HealthConnectManager` directly for the permission contract, so this is consistent with existing practice.
- **Release APK contents.** The seeder class is in the main source set (the data layer, as asked), so it is compiled into release builds. Nothing calls it there, and it cannot write because the release manifest has no write permission.
- **Flag caveat when testing.** Readiness is worst-signal-wins across RHR and RIR. The final flag also depends on the RIR steppers, so set Achieved >= Target to see a pure RHR Green. "Baseline bpm" shows 60 right after evaluating (it is not stored across restarts, as before).
- **Other apps' data.** Health Connect only lets an app delete records it wrote. If other apps hold RHR data, it still mixes into the baseline average.

## Not verified (manual steps on the emulator)
1. Open Readiness (debug build), tap "Green". Grant the write permission when asked; expect "Seeded 8 readings".
2. Tap Evaluate. Expect Resting HR about +1.7%, Baseline bpm 60, and a Green card with Achieved >= Target.
3. Tap Yellow, then Re-evaluate: about +5.0%, Yellow. Tap Red, then Re-evaluate: about +8.3%, Red.
4. Tap Clear: the result line shows "Cleared test data". Re-evaluate: RIR-only behaviour with Resting HR "--".
5. Tap a button repeatedly to confirm readings do not stack up (still 8 after each seed).
6. In the debug build only, confirm the card shows; confirm it is absent from a release build.
