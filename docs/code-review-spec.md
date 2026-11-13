# code-review spec (independent whole-codebase review, REPORT ONLY)

Run in plan mode with **Claude Fable 5.2** selected (`/model`), so the review comes from a different model than the one that wrote most
of the code. **Change nothing:** no code edits, no build-file edits, no commits, no emulator use, no API calls. Read code and run only
read-only commands (`git`, `grep`, the Gradle `testDebugUnitTest` and `lintDebug` tasks are allowed). Never read `local.properties`
or `docs/private/`.

## 1. Scope
All of `app/src/main`, `app/src/test`, `app/src/androidTest`, `app/build.gradle.kts`, `CLAUDE.md`, `docs/training-principles.md`.
`docs/PROJECT_STATE.md` and the reports may be read for context, but every finding must be verified in the code itself.

## 2. What to check (in this order)
1. **Hybrid boundary (CLAUDE.md section 1):** list every place the cloud AI is called and every field of every payload and response DTO.
   Can any AI output influence a weight, a rep target for a session, a readiness flag or a deload, directly or indirectly? Is any
   arithmetic done on the AI side, or natural-language work done locally?
2. **The nine non-negotiable behaviours (CLAUDE.md section 3):** for each rule, state Pass / Fail / Partial with file:line evidence and
   the test(s) that prove it. Trace every path an AI response can take (success, malformed, refusal, max_tokens, hallucinated name,
   structure failure, network error) and confirm each is fail-closed with nothing partially saved.
3. **Layering (section 2):** any `android.*`, `androidx.*`, Room, OkHttp or Health Connect import in `domain/`; any ViewModel that
   depends on a DAO or the AI client; any `valueOf(name)` on persisted enums; DI outside `AutoFitApplication`.
4. **Correctness risks:** coroutine scope misuse, `runBlocking` on the main thread, `!!`, swallowed exceptions that hide real
   failures, Room transactions that should be atomic but are not, migration gaps, time-zone and day-boundary bugs, integer/float
   rounding in the overload maths, state that can be lost on process death.
5. **Test quality:** tests that only exercise fakes and would pass even if production code were wrong; tautological assertions;
   critical paths without a test; timing tests that could be flaky; duplicated test logic. Name the 5 most valuable missing tests.
6. **Maintainability:** dead code, duplicated logic (for example the demo scenario preview copying the Workout screen's inputs),
   overly long functions or files, misleading names or comments, constants outside `AutoFitConstants`.
7. **Anything else** a careful senior reviewer would raise before a university examiner reads this code.

## 3. Rules for findings
- Every finding: **severity** (high = wrong behaviour or a broken guarantee; medium = real risk or a missing test on a critical path;
  low = quality; info), **file:line**, the **evidence** (quote at most 5 lines), **why it matters**, a **suggested fix**, an **effort**
  estimate (S / M / L) and your **confidence** (high / medium / low). Do not report anything you have not confirmed by reading the code.
- Respect the documented design decisions in CLAUDE.md section 4: report them only if the CODE contradicts them.
- Also write a short **"What is done well"** section (5-8 points, with evidence), because the report needs a fair assessment.

## 4. Output
`docs/reports/code-review-fable.md`: header with the date, the model used (exact model name shown by `/model`) and the commit hash
reviewed (`git rev-parse --short HEAD`); a summary table of findings by severity; the rule-by-rule table for section 3; the findings;
the 5 missing tests; "What is done well". Then print only a five-line summary in the terminal. Do not commit.

## 5. Owner afterwards
Bring the summary to the design chat. Fixes are decided there (the code freeze is 21 Nov: only high and cheap medium findings get fixed).
Record in `docs/dev-log.md`: "13/14 Nov: independent code review with Claude Fable 5.2 (report-only)".
