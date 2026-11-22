---
description: Run one AutoFit spec through the full pipeline (preflight, plan, tests first, build, verify, review, fix loop, report, ship card)
argument-hint: docs/<name>-spec.md
---
Run the AutoFit spec pipeline for $ARGUMENTS. Read CLAUDE.md, the spec, and `docs/spec-queue.md` (find its row: gate, plan-review).
Keep your own context small: delegate device testing and review to the subagents named below.

STAGE 0 PREFLIGHT. Run `powershell -ExecutionPolicy Bypass -File scripts\preflight.ps1` (add `-NoDevice` only if the spec has no
UI or flow change; add `-AllowSpecBranch` in overnight mode). If preflight FAILS only because of the emulator (none running, or not AutoFit_Fresh), do NOT change the queue row: STOP
and print "Start AutoFit_Fresh (only that emulator), then run the command again." If it FAILS for another reason, or the spec's
queue gate is not met (check read-only, e.g. Firebase settings with the Firebase plugin), STOP: set the queue row to `blocked`
with the reason and print who must act. Otherwise create the branch: normally `git switch -c spec/<name>` from master; in OVERNIGHT mode (called by `/run-queue overnight`)
from the branch you are on (stacked: the previous spec's branch), and write `stacked on: <branch>` at the top of the report. Set the
queue row to `running`.

STAGE 1 PLAN. Write a short plan (files, order, tests, risks) at the top of `docs/reports/<name>-report.md`. If the queue row says
`plan-review: yes`, print the plan and STOP for the owner's "go". Otherwise continue, unless a STOP condition applies: the spec
conflicts with the code or CLAUDE.md; a Room schema change the spec does not mention; anything in data/ai/, model strings,
local.properties, keys or the real-data emulator; an unclear spec; an existing behaviour assertion would change (CLAUDE.md §8).

STAGE 2 TESTS FIRST. Turn the spec's expected-numbers table and rules into JVM tests. Run them and record that they fail for the
right reason. Commit: `git commit -m "<name>: failing tests"`.

STAGE 3 BUILD. Implement part by part in the spec's order; after each part `.\gradlew.bat assembleDebug testDebugUnitTest` and,
when green, commit `<name>: <part>`. Never commit on master; never push; never merge.

STAGE 4 VERIFY (all must pass; paste the real filtered output into the report):
1. `.\gradlew.bat assembleDebug testDebugUnitTest` green; record the total test count.
2. The spec's androidTest: `powershell -ExecutionPolicy Bypass -File scripts\fresh-test.ps1 -Class <class>`.
3. Unless the spec has no UI change: use the `maestro-tester` subagent with the spec path; it writes `maestro/<name>.yaml` from the
   owner checklist and runs THAT flow only (screenshots to `docs/reports/screens/<name>/`, never the repo root). It returns
   MAESTRO: PASS/FAIL/FLAKY/STOP.
4. Regression without AI: `powershell -ExecutionPolicy Bypass -File scripts\regression.ps1 -Quick` (build, unit, smoke-tagged
   Maestro flows through the CLI). It must print REGRESSION: PASS.
5. Docs the spec lists (CLAUDE.md, PROJECT_STATE, design-changes, training-principles) updated.
A failing gate goes to Stage 6 like a must-fix finding.

STAGE 5 REVIEW. Use the `spec-reviewer` subagent with the spec path and branch. If the queue row says `plan-review: yes`, also use
the pr-review-toolkit agents for test coverage and silent failures on the diff.

STAGE 6 FIX LOOP (max 2 rounds). Fix must-fix and should-fix findings that stay inside the spec's intent, re-run Stage 4, ask the
reviewer again. If the verdict is STOP, or anything still fails after 2 rounds: write `docs/<name>-followup-spec.md` (draft), set the
queue row to `stopped` with the reason, print the ship card with ✗, and STOP.

STAGE 7 REPORT. Complete `docs/reports/<name>-report.md`: plan, changes, gate output, review findings and how each was handled,
choices beyond the spec, could-not-verify, KMP rules line, Write-up (add the design-changes entry yourself). Write
`docs/report/ch5-notes/<name>.md` (what was built, test counts, Maestro flow, 1-3 screenshot paths, 5-10 lines). Commit
`<name>: report and docs`. Set the queue row to `review`.

STAGE 8 SHIP CARD. Print exactly, then STOP and wait (the owner merges):
SHIP CARD: <name>  branch spec/<name>
Gates: build ✓/✗ | unit ✓/✗ (<total>, +<new>) | androidTest ✓/✗ | Maestro ✓/✗/n.a. (<flows>) | docs ✓/✗
Review: <CLEAN | n findings fixed in r rounds | STOP>
Changed: <n files>  Commits: <n>  Stacked on: <master | spec/...>
Open notes: <one line or none>
Merge: git switch master; git merge --ff-only spec/<name>
