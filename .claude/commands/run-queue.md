---
description: Work through docs/spec-queue.md with /ship-spec, one spec at a time, stopping at each ship card or STOP
---
Read `docs/spec-queue.md` and CLAUDE.md.
1. If any row is `review`, check `git branch --merged master` (read-only). Merged → set it `shipped`. Not merged → print its ship
   card again and STOP (the owner merges first; never merge yourself).
2. Pick the first row with status `ready` whose gate is met (check gates read-only). If none: print a table of every remaining row
   with what blocks it and who must act, append the same to `docs/reports/queue-log.md` with the date, and STOP.
3. Run the /ship-spec pipeline for that spec exactly as `.claude/commands/ship-spec.md` describes.
4. When it stops (ship card or STOP), append one line to `docs/reports/queue-log.md`: date, spec, result, test count, and STOP.
Never run two specs at once. Never edit a spec file to make it pass; write a follow-up draft instead.
