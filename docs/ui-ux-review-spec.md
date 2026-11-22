# Spec: ui-ux-review (a ranked list of UI/UX improvements from screenshots; no code change)

Queue row: 11 (runs last tonight). Owner decision: 22 Nov ("yes, proceed"). `/ship-spec docs/ui-ux-review-spec.md`.
Report: `docs/reports/ui-ux-review-report.md`. Schema change: no. AI change: no. plan-review: no.

## 0. Ground rules
CLAUDE.md applies. **Review only: no change to any file under `app/`.** If a fix looks trivial, still only list it.
Output is a document the owner ticks in the morning; the ticked items become a spec for the next night.
AutoFit_Fresh only, demo mode for readiness states, no AI generation (no swap with network on), no clearState.

## 1. Why
The owner wants the UI refined, but design is taste: changing screens unattended risks an app he does not like.
Reviewing first and building only what he ticks keeps him in control and costs one night.

## 2. Rule
1. Capture every main screen on AutoFit_Fresh with Maestro `takeScreenshot` into `docs/reports/screens/ui-review/`:
   Today (Green, Yellow, Red, deload via demo), Readiness, check-in sheet, Workout (empty and mid-session, beginner and
   Consistent), Finish sheet, History, a session detail, Progress, Routines and the routine editor, Profile and Profile edit,
   Settings, onboarding screens if reachable without clearState. Light and dark (`setDarkMode`) for Today, Workout, Progress.
   Reuse Roborazzi images in `docs/reports/screens/` if that spec produced them; do not duplicate.
2. Look at every image (Read the PNG) and review against:
   - Clarity: can a beginner tell what to do next in 3 seconds? Jargon a beginner sees (RIR, RPE, e1RM, deload) without explanation.
   - Hierarchy: one clear primary action per screen; headline vs body sizes; competing buttons.
   - Consistency: spacing, card styles, button styles, capitalisation, units (kg), wording of the same idea across screens.
   - Readability: text cut off or wrapped badly, contrast in dark mode, touch targets under 48 dp, crowded rows.
   - Feedback and states: empty states, loading, errors, what happens after a tap (does the user know it worked?).
   - Accessibility: TalkBack labels on icon-only buttons (check the Compose code for `contentDescription`), font scaling risk.
   - Flow: number of taps for the core journey (open app → finish a logged workout); dead ends; Back behaviour.
3. Read the matching Compose files so each finding names the composable and file, and check `docs/training-principles.md`
   and CLAUDE.md so no suggestion breaks a training rule or the beginner-wording rule.

## 3. Output (`docs/reports/ui-ux-review-report.md`)
- Top: the 5 changes with the biggest user impact, one line each.
- Then a table, ranked: `# | Screen | Problem (what the user experiences) | Suggested change | Impact H/M/L | Effort S/M/L | File | Screenshot | [ ] tick`.
- Group "quick wins" (High impact, Small effort) first. 15–30 findings; no padding.
- Mark anything that would change behaviour, numbers or wording rules as "needs owner decision", not a UI fix.
- End: a draft `docs/ui-polish-spec.md` (status DRAFT, not queued) built from the quick wins, with the Maestro
  must-show / must-not-show lines, so the owner only ticks and approves.

## 4. Tests
None new. /ship-spec Stage 2 (failing tests) is skipped: review-only spec, say so in the report. Gate: `git diff --stat master -- app/` is empty. Unit tests and existing flows unchanged.

## 5. Owner checklist
The owner reads the report in the morning and ticks items; Claude turns the ticked items into `ui-polish-spec.md`.

## 5b. Screens that show this behaviour
All listed in §2.1.

## 5c. Must NOT show
Any change under `app/`.

## 6. Docs
Queue log line only.

## 7. Report impact
Ch 5: heuristic UI/UX review method and the changes adopted (feeds the evaluation section).
