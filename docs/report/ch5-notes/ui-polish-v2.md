# ui-polish-v2 (ch5 note)
- Adopted 13 of the 21 findings of the 23 Nov heuristic UI/UX review as wording and layout fixes (rules 1-14); behaviour findings #7-#9 went
  to post-deload; #11, #14, #16, #21 and the 48 dp tick target are deferred (need design or behaviour decisions).
- Screens no longer say two things at once: the Today caption names a check-in instead of "Not enough data yet" next to "Fatigued"; a
  session done as planned is not "no session"; one percentage per callout; one streak phrase and number ("3 fatigued days in a row")
  on Readiness and Workout; a no-data Yellow is titled "No data yet: holding steady" (DC 33); "16 workouts (goal 3)".
- Layout: full-width routine day cards, "Keep training" first when most sets are unticked, "as planned" under the RIR it explains, one
  title on Profile edit, "-5 s / +5 s" rest controls with spoken labels.
- Tests: 1604 JVM unit tests pass (+16 UiPolishV2Test, 13 failed before the change); 3 text assertions and 4 Roborazzi images updated where
  the spec replaced the words; androidTest UiPolishFlowTest 3/3 on AutoFit_Fresh.
- Maestro: `maestro/ui-polish-v2.yaml` (see report for the result).
- Screenshots: app/src/test/screenshots/today_no_data_light.png, readiness_beginner_hold_light.png
