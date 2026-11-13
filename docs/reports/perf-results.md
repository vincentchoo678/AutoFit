# Performance results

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
