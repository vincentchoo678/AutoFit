---
description: Implement an AutoFit spec from docs/ (prints a plan, then builds without waiting)
argument-hint: docs/<name>-spec.md
---
Read CLAUDE.md and the spec at $ARGUMENTS.

Step 1, plan: print a short plan (files you will create or change, order of the parts, tests you will add) and copy it into the report later. Then continue straight to Step 2 without waiting for approval, UNLESS one of these is true, in which case STOP and ask: the spec conflicts with the current code or CLAUDE.md; the change needs a Room schema change the spec does not mention; the change would touch data/ai/, model strings, local.properties or the real-data emulator; or you are not sure what the spec means.

Step 2, build: implement the parts in the order the spec lists them, building after each part. Run the verify steps from the spec and report the real filtered output. Do not commit. When finished, write your full report (the plan from Step 1, changes, verify output, choices beyond the spec, anything you could not verify) to docs/reports/<spec-name>-report.md and print only a five-line summary. Follow CLAUDE.md section 8 for test edits: make pre-approved edits and list them in the report; STOP before any behaviour-assertion change. The report must end with the Write-up section described there.
