# AutoFit Maestro flows

UI journeys driven through the Maestro CLI. They cost nothing to run (no AI call) and run on the **AutoFit_Fresh** emulator only.

## Run

```
maestro test maestro --include-tags smoke        # the 12 smoke journeys (about 27 min in total, accepted by the owner on 23 Nov)
maestro test maestro/smoke-today.yaml            # one flow
maestro test maestro --include-tags spec         # flows written for individual specs
powershell -ExecutionPolicy Bypass -File scripts\regression.ps1 -Quick   # build + unit tests + smoke flows
```

Before a run, `adb devices` must list exactly one emulator and `adb -s <serial> emu avd name` must say `AutoFit_Fresh`.
Never run against Pixel_8 (real data). Maestro runs only the top-level flows in this folder; `common/` is not run directly.

## Tags

| Tag | Meaning |
|---|---|
| `smoke` | Core user journey, one per area; part of the nightly and `-Quick` regression |
| `spec` | Flow written for one spec (its owner checklist) |
| `<area>` | today, readiness, workout, history, progress, routine, swap, settings, checkin, profile, plates |

## Shared subflows (`maestro/common/`)

| Subflow | Env | What it does |
|---|---|---|
| `launch-today.yaml` | none | Launch, wait for Today, discard an unfinished workout if one is shown |
| `set-profile.yaml` | `LEVEL`: new, some, returning, consistent | Sets the experience level; always taps "Keep current routine" |
| `set-demo.yaml` | `SCENARIO`: off, green, yellow, red, deload | Switches demo mode; checks Today's "Demo mode: <Scenario>" banner and selects once more if the tap was missed |
| `set-demo-select.yaml` | `SCENARIO` | One selection pass for set-demo (centred chip, tap, back to Today); not called by flows directly |
| `start-empty-workout.yaml` | none | Starts an empty workout from Today |
| `add-exercise.yaml` | `EXERCISE` | Adds a library exercise to the open workout |
| `log-set.yaml` | `EX`, `SET`, `KG`, `REPS`, `RIR` (optional) | Types and ticks one set (1-based indexes) |
| `finish-workout.yaml` | none | Finishes the workout and reaches the summary |

## Rules

- Every smoke flow starts with `common/launch-today.yaml`, is independent of the others, and leaves the app usable
  (demo off, profile Consistent unless the flow is about the profile).
- Every flow ends with `assertNotVisible` for `.*keeps stopping.*` and `.*isn't responding.*`, and takes 1-3 screenshots.
- Never use `clearState`, `clearKeychain`, `pm clear` or uninstall. Flows start from the app's current state.
- Routines are built manually. Never trigger AI generation or an online swap (it calls the billed Claude API); the swap flow
  uses `setAirplaneMode`.
- Select by test tag (`id:`), defined in `presentation/common/TestTags.kt`. A flow that cannot be automated without an app
  change is kept as a skipped flow with the reason in its header.
- A smoke flow gets at most 3 fix attempts overnight; after that it is marked skipped with the failure reason.
