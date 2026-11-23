stacked on: spec/workout-test-tags

# maestro-smoke-suite report

## Plan
- Files: maestro/common/*.yaml (7 subflows), maestro/smoke-*.yaml (12 journeys), refactor beginner-red-hold.yaml and
  why-this-weight.yaml onto subflows, maestro/README.md, docs/test-plan.md. App code: none (TestTags ids only if missing, listed below).
- Order: subflows, flows 1-12, refactor of the two spec flows, README/docs.
- Tests: the flows are the tests (no domain change; no JVM tests). Gate: smoke tag passes twice in a row, <15 min, regression -Quick PASS.
- Risks: flows needing an app change become skipped flows with a reason; emulator state leftovers; Health Connect state.
