   ---
description: Implement an AutoFit spec from docs/
argument-hint: docs/<name>-spec.md
   ---
Read CLAUDE.md and the spec at $ARGUMENTS. Implement the parts in the order the spec lists them, building after each part. First give me a short plan listing the files you will create or change, then do it. Run the verify steps from the spec and report the real filtered output. Do not commit. When finished, write your full report (changes, verify output, choices beyond the spec, anything you could not verify) to docs/reports/<spec-name>-report.md and print only a five-line summary. Follow CLAUDE.md section 8 for test edits: make pre-approved edits and list them in the report; STOP before any behaviour-assertion change. The report must end with the Write-up section described there.