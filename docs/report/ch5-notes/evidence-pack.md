# evidence-pack (ch5 note)
- Refreshed the Chapter 5 evidence from runs made on 23 Nov: test inventory (1,566 JVM tests in 141 classes, 128 instrumented in 10
  classes, 15 Maestro flows), NFR evidence per requirement, performance results, traceability Table E for every spec since 13 Nov.
- NFR-01: maths p95 4.961 ms over 3,000 runs (budget 50 ms). DB read paths: all medians under the 100 ms budget.
- Performance (debug, AutoFit_Fresh just after a cold boot, host memory low): cold start median 2.6 s, release APK 2.58 MB; not like
  for like with the 13 Nov Pixel 8 run, so no trend is claimed.
- Files: docs/reports/test-inventory.md, nfr-evidence.md, perf-results.md, docs/report/traceability.md (Table E).
