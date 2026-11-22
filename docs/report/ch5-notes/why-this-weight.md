# why-this-weight (ch5 note)
- Built: a `PrescriptionReason` (27 codes + numbers + modifiers) on every overload result; `ReasonText.kt` words it; the Workout callout shows one plain sentence and expands to "Based on: last session ... · today: ...".
- No weight, rep or percent changed; `rationale` kept for existing tests.
- Tests: 1508 JVM unit tests pass (+62: ReasonCodeTest 31, ReasonTextTest 31); androidTest WhyThisWeightFlowTest passes on AutoFit_Fresh.
- Maestro: `maestro/why-this-weight.yaml` passes (157 commands). Regression `beginner-red-hold.yaml` FAILS (point taps; follow-up spec drafted).
- Screenshots: docs/reports/screens/why-this-weight/red-reason.png, based-on-expanded.png
