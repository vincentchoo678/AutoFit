# Performance results

Written by `scripts/perf-check.ps1` (raw numbers, not edited); the newest run is first, older runs are kept below for comparison.

| Metric | 23 Nov 16:39 (AutoFit_Fresh) | 13 Nov 11:20 (Pixel 8 emulator, 462 imported workouts) |
|---|---|---|
| Cold start median (10 runs) | 2,613 ms (min 2,506, max 2,870) | 1,303 ms (min 1,262, max 2,222) |
| Total PSS 5 s after start | 125,650 KB | 126,560 KB |
| History scroll, janky frames | 44.54 % of 339 (p50 30, p90 53, p99 61 ms) | 23.05 % of 486 (p50 28, p90 48, p99 97 ms) |
| APK size | debug 22.95 MB; release (unsigned, R8) 2.58 MB | debug 22.60 MB |

**Not like for like.** The 23 Nov run used a different emulator (AutoFit_Fresh, test data only) started by a cold boot about 10 minutes
earlier, while the PC had about 1.6 GB of 16 GB free; the 13 Nov run used the Pixel 8 emulator with real imported history. A just-booted
emulator on a memory-starved host is slower, so the cold-start and jank differences say more about the host than the app. Both are debug
builds (upper bounds). Re-run on a rested emulator before quoting a trend.

## 23 Nov 2026 run (AutoFit_Fresh)

Device: sdk_gphone64_x86_64 (AVD AutoFit_Fresh), API 37. Date: 2026-11-23 16:39. Debug build: slower than release, so these are upper bounds.

## Cold start (`am start -W` TotalTime, 10 runs)
- min: 2506 ms, median: 2613 ms, max: 2870 ms
- all runs: 2870, 2707, 2749, 2554, 2580, 2664, 2612, 2506, 2614, 2605 ms

## Memory (5 s after the last start)
- TOTAL PSS: 125650 KB
- Java heap: 18768 KB, Native heap: 11404 KB

## Scrolling, History (10 flings)
- Total frames: 339, janky: 151 (44.54 %)
- Frame time percentiles: p50 30 ms, p90 53 ms, p99 61 ms

## APK size
- debug/app-debug.apk: 22.95 MB
- release/app-release-unsigned.apk: 2.58 MB

## 13 Nov 2026 run (Pixel 8 emulator)

Device: sdk_gphone64_x86_64, API 37. Date: 2026-11-13 11:20. Debug build: slower than release, so these are upper bounds.

## Cold start (`am start -W` TotalTime, 10 runs)
- min: 1262 ms, median: 1303 ms, max: 2222 ms
- all runs: 2222, 1305, 1312, 1266, 1263, 1362, 1331, 1262, 1301, 1280 ms

## Memory (5 s after the last start)
- TOTAL PSS: 126560 KB
- Java heap: 21236 KB, Native heap: 11972 KB

## Scrolling, History (10 flings)
- Total frames: 486, janky: 112 (23.05 %)
- Frame time percentiles: p50 28 ms, p90 48 ms, p99 97 ms

## APK size
- debug/app-debug.apk: 22.60 MB
