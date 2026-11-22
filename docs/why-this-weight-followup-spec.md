# Spec (DRAFT): beginner-red-hold Maestro flow without point taps

Follow-up to why-this-weight. Not approved. Merge with queue row 8 (workout-test-tags).

## Problem
`maestro/beginner-red-hold.yaml` ticks sets and uses the sheet Finish with point taps (86%,65/73/80%, 50%,85% ...). The why-this-weight
reason line is now two lines, so the set rows moved up and the flow fails at "How did that feel?" (4 runs; recalibrating to 61/67/74% did not fix it).
Any later change to the callout height will break it again.

## Rule
Give set rows (tick button per set number), the keypad and the Finish sheet `testTag`s, and rewrite the flow with `tapOn: id:` selectors only.
No behaviour change. The flow keeps its existing assertions (the reason assertion already updated to ".*you're not feeling your best today.*").

## Done when
All flows in maestro/ pass on AutoFit_Fresh, including beginner-red-hold and why-this-weight.
