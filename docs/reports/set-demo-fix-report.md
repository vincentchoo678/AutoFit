# set-demo-fix report

stacked on: spec/evidence-pack

Owner request (23 Nov 16:30): fix `maestro/common/set-demo.yaml` (missed demo tap) on its own branch and run `smoke-readiness-matrix` twice.
Test-flow fix only: no file under `app/` changed.

## Defect
`smoke-readiness-matrix` failed twice on 23 Nov (15:26 in `regression.ps1 -Quick`, 15:27 re-run): after `common/set-demo.yaml` tapped
`demo_green`, Today still showed the real readiness. On the device the stored scenario (`shared_prefs/autofit_demo.xml`) kept the
previous value ("off"; on a diagnostic run Green and Yellow worked and the Red tap was lost, value stayed "yellow"). Running set-demo on
its own worked. So the tap on the chip sometimes did not register. These two failures are the regression evidence on the old subflow.

## Fix
- `maestro/common/set-demo-select.yaml` (new): one selection pass. The chip is scrolled into full view and **centred**
  (`centerElement: true`), the flow waits for the scroll to settle, then taps.
- `maestro/common/set-demo.yaml`: runs one pass, then **checks the result on Today's banner** ("Demo mode: <Scenario>", hidden when Off;
  the chip itself exposes no selected state). If the banner is wrong it runs one more pass. The callers' own assertions still decide.
- `maestro/README.md`: both subflows listed.

## Verification (AutoFit_Fresh, after the 16:29 cold boot)
`maestro test maestro/smoke-readiness-matrix.yaml`, twice:
- run 1 (2026-11-23_164259): PASS, 151 commands COMPLETED, 13 SKIPPED (conditional steps), 1 WARNED (optional "Keep current routine"), 0 FAILED
- run 2 (2026-11-23_164710): PASS, same counts
Stored scenario after each run: "off" (the flow's last step). In both runs the first tap landed, so the retry pass was not needed; the
centring before the tap is the likely fix, the banner check is the safety net.

## Write-up (draft row for docs/defects.md)
| id | Found | Area | Symptom | Cause | Fix | Test |
|---|---|---|---|---|---|---|
| MAE-01 | 23 Nov | Maestro subflow | smoke-readiness-matrix fails: demo scenario not applied | chip tap in set-demo sometimes not registered (scroll not settled / chip not centred) | centre + settle before the tap; check Today's demo banner, retry once | smoke-readiness-matrix PASS twice |
