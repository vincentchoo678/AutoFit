# Spec: <name> (<one line: what changes for the user>)

Run order / queue row: <#>. Owner decision: <date or n/a>. `/ship-spec docs/<name>-spec.md`.
Report: `docs/reports/<name>-report.md`. Schema change: yes/no. AI change: yes/no. plan-review: yes/no.

## 0. Ground rules
CLAUDE.md applies in full. <Any extra STOP condition for this spec.>

## 1. Why
<The user problem, with evidence: report, defect, owner testing, lecturer feedback.>

## 2. Rule
<Exact behaviour, the classes/functions involved (names from a code read), constants (in AutoFitConstants), what stays untouched.>

## 3. Expected numbers (JVM tests)
| # | Situation | Expected (was) |
|---|---|---|
<Every rule branch and the "unchanged" cases. These become the Stage 2 failing tests.>

## 4. End-to-end test (androidTest, `scripts\fresh-test.ps1 -Class …`)
<One flow test class: setup, action, assertion.>

## 5. Owner checklist (becomes `maestro/<name>.yaml`)
<Numbered steps a person would tap through on AutoFit_Fresh, with the exact text each screen must show. No clock changes, no
clearState, no AI generation. Say which screens must show the new behaviour, so the reviewer can check every one.>

## 6. Docs
<CLAUDE.md / PROJECT_STATE / training-principles / design-changes DC n / user-guide.>

## 7. Report impact (for Claude in claude.ai)
<Chapters, figures, tables and FR/NFR rows to update once shipped.>
