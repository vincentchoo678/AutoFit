# Black screen on launch (emulator-5554), 13 Nov 2026

## Symptom
Debug build on emulator-5554 (AVD `Pixel_8`, Play image, user build): the splash logo shows, then the screen goes black.
No crash and no ANR. The process is alive, MainActivity is resumed, and `Displayed +2.7s` is logged.

## Verdict
**This is not an app bug.** The emulator's graphics path was in a bad state: newly started processes produced frames
that reached the screen black. A cold boot of the AVD fixed it. The app code was not changed. Data on the emulator was
not touched: no uninstall, no clear, no `pm clear`, and the database file was never accessed.

## Evidence (in the order it was gathered)

| # | Check | Result |
|---|-------|--------|
| 1 | `debuggerd -j <pid>` | Not possible: "root is required" (Play image, `ro.build.type=user`). |
| 2 | `run-as com.autofit kill -3` | Trace written to `/data/anr/trace_00`, but it can't be read without root. |
| 3 | Java thread dump via JDWP (`adb forward tcp:8700 jdwp:<pid>` + `jdb … where all`) | Main thread idle in `Looper.loop`/`nativePollOnce`. All `arch_disk_io_*` (Room) threads parked in `LinkedBlockingQueue.take`. All `DefaultDispatcher` workers parked. **No blocked main thread, no deadlock, no `runBlocking`, no open Room transaction.** |
| 4 | Did the start gate's profile flow emit? (`uiautomator dump`) | **Yes.** The live hierarchy contains the full Today screen ("Upper A", "Start workout", "7 weeks in a row on target", bottom tabs). The gate had already navigated past `gate`. |
| 5 | Screenshot of the same moment | Fully black below the status bar, even though the hierarchy is populated. |
| 6 | `dumpsys gfxinfo com.autofit` | Frames being rendered (13 → 29 → 48), about 95% janky. The app was drawing. |
| 7 | `dumpsys window` | First capture: `mDrawState=HAS_DRAWN`, `Surface shown=false`. After Home and a warm relaunch: `shown=true`, but still black. So the surface being hidden by WindowManager was a side effect, not the cause. |
| 8 | Fresh `adb install -r` of the current tree, then launch | Rendered correctly once. Every later cold start was black, with or without force-stop timing gaps and with or without `--splashscreen-show-icon`. A second reinstall + launch was also black, so "first launch after install" was not reliably good. |
| 9 | **Bisect:** build of HEAD `9c4f898` (before the uncommitted ai-evaluation changes) in a temporary worktree, `adb install -r`, 3 launches | **Also black, 3/3.** The regression is not in the ai-evaluation diff. |
| 10 | Fresh system **Settings** app (view only) | **Also black** while rendering frames (27 frames). The long-running launcher still drew correctly. SurfaceFlinger reported `HWC missed frame count: 15709`. |
| 11 | `adb reboot` (no wipe) | The emulator host process exited instead of restarting. |
| 12 | Cold boot: `emulator -avd Pixel_8 -no-snapshot-load` | Boot OK, `com.autofit` and all data present. |
| 13 | Current working-tree build, 3 cold starts (force-stop + start with Studio's flags) | **Today screen renders 3/3** with the owner's data. Rendered again after the instrumented run. |

Point 10 settles it: a system app that AutoFit cannot affect showed the same black output. Point 13 shows that the
unchanged build works once the emulator's graphics state is reset.

## Probable trigger (not proven)
The process in `docs/private/app-log.txt` was started by Android Studio with debug agents attached
(`code_cache/.studio/instruments-*.jar`, `startup_agents/*.so`, "Redefining intrinsic method"). The system log also shows
Studio's `force-stop` + immediate `am start` being merged into the dying task's CLOSE transition
(`Combining startAct into #1017(CLOSE) from appDied`). The black output continued without agents and with spaced launches,
though, so these are noted only as context. The emulator's gfxstream / host-GPU state is the confirmed fault. What put it
into that state was not determined.

## The background SQLite transaction
The `beginTransaction` lines (hidden-API access from `FrameworkSQLiteDatabase` about 1 s after start) are Room's normal
startup work. The thread dump shows no thread inside a transaction afterwards.

## Fix
- **Code:** none. There was no confirmed app cause, so no code change and no regression test. An emulator graphics fault
  cannot be reproduced in a JVM or instrumented test.
- **Environment:** cold boot the AVD (Device Manager → ⋮ → Cold Boot Now, or `emulator -avd Pixel_8 -no-snapshot-load`).
  If it comes back, also try switching the AVD's Graphics setting (Hardware ↔ Software / SwiftShader).

## Verification after the cold boot (13 Nov 2026, 17:0x)
- `.\gradlew.bat assembleDebug assembleDebugAndroidTest`: BUILD SUCCESSFUL.
- `.\gradlew.bat testDebugUnitTest --rerun`: 107 suites, **1139 tests, 0 failures, 0 errors**.
- Instrumented (`adb install -r` both APKs + `am instrument -w com.autofit.test/androidx.test.runner.AndroidJUnitRunner`):
  **OK (116 tests)**.
- Manual: app launches to the Today screen with existing data.

## Side effects of the investigation
- The HEAD build was briefly installed for the bisect. The current working-tree build was reinstalled straight after,
  and is what is on the emulator now.
- The temporary worktree (including its copy of `local.properties`) was deleted and pruned.
- The emulator was rebooted once and then cold-booted. No data was wiped.
