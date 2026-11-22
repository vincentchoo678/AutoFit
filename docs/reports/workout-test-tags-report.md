# workout-test-tags report

stacked on: spec/why-this-weight is merged into master; this branch is spec/workout-test-tags (resumed at Stage 4, 23 Nov, owner decision A in `docs/workout-test-tags-followup-spec.md`).

## Changes
- `presentation/common/TestTags.kt` (new ids, uniqueness check) and `testTag` / semantics only on workout, today, check-in, readiness, nav, profile, settings.
- Root `testTagsAsResourceId`, also set inside `AutoFitSheet` (a ModalBottomSheet is its own window).
- `maestro/why-this-weight.yaml` and `maestro/beginner-red-hold.yaml` use id selectors, no point taps.
- Resume fix: `beginner-red-hold.yaml` waited for `workout_add`, but an empty workout opens the picker directly, so it now waits for "Add exercises" (3 places, commit 22e8cc6).

## Gate output (real)
- Regression -Quick (23 Nov): `Unit tests: PASS (1510)`, `Maestro: PASS (2 flows)`, `REGRESSION: PASS`.
- androidTest (TestTagsSmokeTest): passed in the earlier session; not re-run in this session.
- Health Connect showed "Not connected" on AutoFit_Fresh, so the flow premise held.

## Review (spec-reviewer): FIX-NEEDED
1. must-fix: `app/src/main/assets/exercise_guides.json` (2831 lines) was swept in by commit 0e4855f; unrelated to the spec. **NOT FIXED**: `git rm --cached` needed Bash approval, which was not available overnight. Fix: `git rm --cached app/src/main/assets/exercise_guides.json` and commit (file stays on disk).
2. must-fix: report missing: this file.
3. should-fix: pipeline/permission files in the diff (`scripts/run-overnight.ps1`, `.claude/commands/ship-spec.md`, `.claude/agents/spec-reviewer.md`, CLAUDE.md §8 exception). The overnight policy was approved by the owner on 22 Nov per the queue; the runner allow-list line is for the owner to confirm.
4. should-fix: `docs/done-as-planned-followup-spec.md` is on this branch; belongs to another spec.
5. note: `keypad(key)` tag is defined but unused (system keyboard cannot be tagged) and there is no `nav_progress` tab: both deviations from the spec.
6. note: Today readiness card merges semantics, so `today_readiness_headline` is not selectable by Maestro `id:`.

## Pre-approved test edits
- `WhyThisWeightFlowTest.kt`: tag `why_this_weight` renamed to `workout_ex_1_callout` (signature/tag-only change).

## Could not verify / open
- Finding 1 above is open; owner must untrack the file before merging.

## Write-up
Test-only change: stable `testTag` ids so Maestro flows no longer use text or point taps. No behaviour or design change; no design-changes.md entry needed beyond the CLAUDE.md §6 line already added.
