---
description: Daytime autopilot. Runs every ready spec in docs/spec-queue.md through /ship-spec in this session, one after another, with ntfy progress, a live progress file, a final report and a dev-log row. Start it with /goal.
argument-hint: "[until HH:MM] [max N]"
---
Arguments: "$ARGUMENTS" (optional "until HH:MM", default 22:00; optional "max N", default 6 specs).
Read CLAUDE.md, docs/spec-queue.md and .claude/commands/ship-spec.md. The owner is nearby but may be away from the screen:
never wait for an answer in chat; notify and carry on. If the owner does write in chat, follow it.

TRUTH LIVES IN FILES. The progress file `docs/reports/autopilot/<YYYY-MM-DD>.md` and the queue are the source of truth. Re-read
both at the start of every spec and after any context compaction; never rely on memory of earlier specs.

NOTIFY (ASCII only, short, one call each; costs almost nothing):
`powershell -ExecutionPolicy Bypass -File scripts\notify.ps1 -Title "<title>" -Message "<text>" [-Priority high]`
Send only these: autopilot started; each spec START; each spec SHIP or STOP; NEEDS YOU (-Priority high) when something only the
owner can do comes up; the FINAL summary plus the final report file. No per-stage pings.

STEP 0 SETUP (once per day; skip any part already done)
1. Create or resume the progress file (template at the end). If it exists, resume from it.
2. Housekeeping, only where not already present. Never commit on master: if on master, first `git switch -c spec/autopilot-housekeeping`
   (it becomes the base for the first spec). Commit as `pipeline: autopilot housekeeping`:
   a. `scripts/preflight.ps1`, the `$dirty` line: extend the ignored pattern `docs/spec-queue\.md|docs/reports/queue-log\.md` to
      `docs/spec-queue\.md|docs/reports/queue-log\.md|\.idea/|docs/reports/autopilot/` (IDE files and this log are not code).
   b. `.claude/commands/ship-spec.md` STAGING RULE: "Never commit `app/src/main/assets/exercise_guides.json` or anything under
      `Claude outputs/`." becomes "Never commit `Claude outputs/`, or `app/src/main/assets/exercise_guides.json` unless the spec is
      about exercise guides (it is in .git/info/exclude, so add it with `git add -f`)."
   c. `.claude/commands/ship-spec.md` STAGE 5: after "Use the `spec-reviewer` subagent with the spec path and branch." add
      "For a HIGH-RISK spec (it changes a saved value, a behaviour assertion, the Room schema or data/ai/, or has
      `plan-review: yes`), spawn the reviewer with model opus; otherwise its default (sonnet)."
   d. Add this file and `scripts/notify-file.ps1` to git if they are untracked.
3. Device: `adb devices` must show exactly one emulator, AutoFit_Fresh. If not: NEEDS YOU "Start AutoFit_Fresh only (close
   Pixel_8)"; run only specs with no UI change; if there are none, go to FINAL.
4. Notify "Autopilot started" with the ready rows in order.

LOOP (one spec at a time)
1. Re-read the queue and the progress file. Rows in `review`: if merged (`git branch --merged master`), set `shipped`.
2. Pick a row in `running` first (resume it from the last stage its report shows), else the first `ready` row whose gate is met
   ("X shipped" is also met by X in `review`). Skip `stopped` and `blocked` rows. Nothing left, past "until", or max reached: FINAL.
   START CUTOFF: do not start a new spec if fewer than 90 minutes remain before "until"; go straight to FINAL (a `running` row
   being resumed is not a new start).
3. Base branch: the newest branch whose row is `review` (the tip of the chain), else master. NEVER stack on a stopped spec's
   branch. The tree must be clean before switching; commit leftovers on their own spec branch as `<name>: wip`.
4. Notify START "<spec> (<n> of <ready count>) on <base>". Log the start time in the progress file.
5. Run `.claude/commands/ship-spec.md` for the spec with the OVERNIGHT rules (AUTO-DECIDE, TIME BOX, STAGING RULE,
   `-AllowSpecBranch`, branch from the base in step 3), with these changes to Stage 4 item 4:
   TIERED SMOKE. Do not run `regression.ps1 -Quick` per spec (the full smoke suite takes about 27 min). Run only the smoke flows
   for the screens the spec touches, one file at a time (`maestro test maestro/<flow>.yaml`), plus `smoke-today.yaml`. Map the
   spec's "Screens that show this behaviour" and the changed files to area tags: Today=today, check-in=checkin,
   Readiness=readiness, Workout/Summary/rest timer=workout, History=history, Progress=progress, Routine editor=routine,
   Swap=swap, Settings=settings, Profile/beginner wording=beginner, Plates=plates. Run the whole suite (`regression.ps1 -Quick`)
   when the diff touches shared code: TestTags, theme, navigation, common components, data/, domain/, Room. No UI change: no
   Maestro at all (`-NoDevice`).
   FLAKE RULE. A smoke flow that fails on a screen the spec did not touch: re-run that flow once. Passes: note "flaky: <flow>"
   and continue. Fails again: add it to "Known failing flows" in the progress file (first seen after <spec>), continue, and flag it
   in the final report. A flow already listed there does not block later specs. A failing flow on a screen the spec touched is a
   real failure (ship-spec fix loop).
   DEVICE RULE. Flows failing within seconds, DeviceServerDied, "no devices" or a frozen screen means the emulator, not the app:
   commit WIP, set the row `stopped` (reason: emulator), NEEDS YOU "Emulator stuck: cold boot AutoFit_Fresh", then continue
   only with specs that have no UI change.
   INFRA RULE. If `regression.ps1` or a smoke run reports "no result line", "0 of 0 flows" or an empty Monkey line, that is INFRA,
   not a test failure: run `adb devices`. Emulator missing or offline: NEEDS YOU "emulator/infra" and wait for it. Present: retry
   the run once. Only a run where tests actually executed and failed counts as FAIL for skip-and-continue. This applies to the
   FINAL `regression.ps1 -Full` too.
   DATA-DRIFT RULE. When a spec's behaviour depends on readiness history (deload, red streak, beginner hold), the main proof is
   JVM tests with the spec's expected numbers. Use demo mode for any screen check. Do not judge it from AutoFit_Fresh's real
   history (red streak ~28).
6. When ship-spec ends: update the progress row (end time, result, branch and base, unit total and new, flows run, review verdict,
   auto-decisions, owner actions) and append the queue-log line exactly as `/run-queue` step 4 defines.
   SHIP: notify "SHIP <spec>" with "unit <n> (+<new>), maestro <flows>, review <verdict>[, AUTO-DECIDED: <one line>]".
   STOP: commit WIP on the spec branch, set the row `stopped` with the reason and who acts, notify -Priority high
   "STOP <spec>: <reason>. Continuing with <next>". If the owner answers in chat, apply it and set the row back to `ready`.
7. Three STOPs in a row means the setup is wrong, not the specs: go to FINAL.

FINAL
1. If at least one spec shipped today and the device is healthy, run
   `powershell -ExecutionPolicy Bypass -File scripts\regression.ps1 -Full` (zero tokens: all androidTests, every Maestro flow,
   monkey). Failures already in "Known failing flows" are reported as known; anything new is listed first.
2. Write `docs/reports/autopilot/<date>-final.md` (template at the end).
3. Append one row to `docs/dev-log.md` (AI-use disclosure table):
   `| <date> | Claude Code (autopilot) | Implemented <specs> via /ship-spec[; auto-decided: ...] | Owner: review ship cards and merge (pending) | <first>..<last commit> |`
4. Commit the progress file, the final report and the dev-log row on the tip branch: `autopilot: <date> report`.
5. Notify title "Autopilot done", message "Shipped: <list>. Needs you: <list or none>. Full regression: <verdict>.
   Report: docs/reports/autopilot/<date>-final.md". Then send the file:
   `powershell -ExecutionPolicy Bypass -File scripts\notify-file.ps1 -Path docs\reports\autopilot\<date>-final.md -Title "Autopilot report <date>"`
6. Print the report's "Owner to-do" and "Merge train" sections in chat and stop.

Never merge, never push, never edit a spec to make it pass, never touch the runner allow list, permissions, data/ai/, keys or the
Pixel_8 emulator.

PROGRESS FILE TEMPLATE (`docs/reports/autopilot/<date>.md`)
# Autopilot <date>
Started <HH:MM> on <branch>; until <HH:MM>; max <N>.
| # | Spec | Start | End | Result | Branch (base) | Unit | Smoke flows run | Review | Auto-decided | Owner action |
|---|------|-------|-----|--------|---------------|------|-----------------|--------|--------------|--------------|
## Known failing flows
## Flaky flows seen
## Log
- <HH:MM> <event>

FINAL REPORT TEMPLATE (`docs/reports/autopilot/<date>-final.md`)
# Autopilot report <date>
**Shipped <n> | Stopped <n> | Needs you <n> | <start>-<end> (<h> h) | Full regression: <PASS or FAIL (parts)>**
## Owner to-do (in order)
1. <action, with the exact command or screen>
## Merge train (in order, each ff-only; every unmerged `review` branch, oldest first, following the "stacked on" lines)
    git switch master
    git merge --ff-only spec/<oldest>
    ...
    git push origin master
## Specs
| Spec | Result | Gates | Review | Auto-decided (follow-up spec) | Report | Ch5 note |
## Auto-decisions to check
## Test health
Unit total <n> (+<new today>); smoke <pass>/<total>; known failing; flaky.
## Pipeline issues seen today
One line each: what went wrong and the suggested fix (feeds the next pipeline version).
## Docs written
Reports, ch5 notes, design-changes entries, dev-log row.
