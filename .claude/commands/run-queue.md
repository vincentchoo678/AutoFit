---
description: Work through docs/spec-queue.md with /ship-spec. Default - stop at each ship card. "overnight" - run exactly ONE spec, stacked on the current spec branch, then end (scripts\run-overnight.ps1 calls this once per spec).
argument-hint: "[overnight]"
---
Mode: "$ARGUMENTS" ("overnight" or empty). Read `docs/spec-queue.md` and CLAUDE.md.

1. Rows in `review`: check `git branch --merged master` (read-only). Merged → set `shipped`.
   - Default mode, not merged → print its ship card again and STOP (the owner merges first; never merge yourself).
   - Overnight mode, not merged → leave it in `review`; it counts as done for gates that say "<spec> shipped".
2. Pick the first row with status `ready` whose gate is met (read-only checks; in overnight mode "X shipped" is also met by X in
   `review`). If none: append `<date> | - | NONE READY | <one line per remaining row: what blocks it, who acts> | END` to
   `docs/reports/queue-log.md`, print the same table, and end.
3. Run the pipeline in `.claude/commands/ship-spec.md` for that spec. Overnight mode: Stage 0 uses
   `scripts\preflight.ps1 -AllowSpecBranch` and the new branch is created from the CURRENT branch (stacked); never switch to
   master and never merge.
4. When it ends, append exactly one line to `docs/reports/queue-log.md`:
   `<date time> | <spec> | SHIP spec/<name> (stacked on <base>) | unit <n> (+<new>), androidTest ✓/✗, maestro ✓/✗, review <verdict> | SHIP`
   or `<date time> | <spec> | STOP: <one-line reason> | <stage> | STOP`.
   Overnight mode also runs `powershell -ExecutionPolicy Bypass -File scripts\notify.ps1 -Title "<SHIP or STOP>: <spec>" -Message "<line>"`.
5. Default mode: after a SHIP, STOP and wait for the owner. Overnight mode: end the session after that one spec (the night script
   starts a fresh session for the next one).
Never run two specs at once. Never edit a spec file to make it pass; write a follow-up draft instead.
