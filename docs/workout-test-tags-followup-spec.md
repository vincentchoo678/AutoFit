# Follow-up (draft): workout-test-tags, Maestro gate blocked by Health Connect state

Status: DECIDED 22 Nov 23:40: option A. Owner revokes AutoFit's Health Connect permission on AutoFit_Fresh, then the run resumes at Stage 4. The flow stays unchanged.

## Finding
After the tag change, `maestro/beginner-red-hold.yaml` fails at step 1: `assertVisible: "Not connected"` on Profile. AutoFit_Fresh now
shows Health Connect "Connected" (emulator state, not an app regression). The flow's premise is "no Red heart-rate reading".

## Done on spec/workout-test-tags
- `AutoFitSheet` now sets `testTagsAsResourceId` itself: a ModalBottomSheet is its own window, so the root flag did not reach
  `checkin_*` / `finish_sheet_*` tags.
- `why-this-weight.yaml`: scrolls to each `demo_*` id (the "Demo mode" header left the options off-screen) and scrolls once more
  before the tap. Runs without a failure line on AutoFit_Fresh.

## Options (owner picks)
A. Disconnect Health Connect on AutoFit_Fresh (revoke permission in the HC app), then re-run `regression.ps1 -Quick`.
B. Relax the flow: make the "Not connected" assertion optional (HC connected with no data should behave the same: no heart-rate
   reading). Weakens the flow's guard on its premise.
Remaining gates after that: regression -Quick PASS, spec-reviewer, report and ch5 note.
