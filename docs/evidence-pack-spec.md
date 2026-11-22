# Spec: evidence-pack (refresh the Chapter 5 evidence files from the current code)

Queue row: 10 (last tonight). Owner decision: report plan Rule 8. `/ship-spec docs/evidence-pack-spec.md`.
Report: `docs/reports/evidence-pack-report.md`. Schema change: no. AI change: no. plan-review: no.

## 0. Ground rules
Docs and measurement only: no production code change. Measurements run on AutoFit_Fresh through the existing scripts
(`perf-check.ps1`, `fresh-test.ps1`, `regression.ps1`), never `connected*`. Numbers are copied from real output, never estimated.

## 1. Why
Chapter 5 cites `docs/reports/test-inventory.md`, `nfr-evidence.md` and `perf-results.md`, last regenerated before the 17–22 Nov
specs. The report needs current counts.

## 2. Rule
- Regenerate `docs/reports/test-inventory.md`: per test class: file, count, what it covers (one line), grouped domain / data /
  presentation / androidTest / Maestro flows / screenshot tests; totals at the top; date and commit.
- Re-run `scripts\perf-check.ps1` (if it needs a flag or takes over 20 minutes, run the quick mode and say so) and update
  `perf-results.md` with the new numbers next to the old ones (date both).
- Update `nfr-evidence.md`: each NFR row points to the current test/flow/report that proves it; mark any NFR without evidence.
- Update `docs/report/traceability.md`: FR → spec → tests → Maestro flow, adding why-this-weight, beginner-red-hold and every spec
  shipped tonight.
- `docs/report/ch5-notes/README.md`: index of the ch5 notes with one line each.

## 3. Expected numbers
Totals in test-inventory match the JUnit XML counts from the same run (state both).

## 4–5. Tests / checklist
Not applicable (docs). The reviewer checks every number against the run logs in `docs/reports/test-runs/`.

## 6. Docs
The files above.

## 7. Report impact
Ch 5 tables (test counts, NFR evidence, performance), Ch 3 traceability appendix.
