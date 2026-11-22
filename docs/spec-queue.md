# Spec queue

Read by `/run-queue` and `/ship-spec`. Order approved by the owner on 22 Nov (D1). Owner merges every ship card (D3).
Statuses: `needs-spec` → `awaiting-approval` → `ready` → `running` → `review` → `shipped`; or `blocked` (gate not met) / `stopped` (needs the owner).
Only `ready` rows whose gate is met are run. One spec at a time on the app; `api-proxy` may run in its own worktree.

| # | Spec | Status | Gate before start | Owner action needed | plan-review |
|---|------|--------|-------------------|---------------------|-------------|
| 0 | beginner-red-hold (+ ui follow-up) | shipped (57cad07) | — | — | no |
| 1 | google-signin | blocked | Firebase Auth: Email/Password ON, email enumeration protection ON, password policy and templates set (google-signin-spec §6) | Vincent: Firebase console | yes |
| 2 | why-this-weight | stopped (Maestro regression: beginner-red-hold point taps; see docs/why-this-weight-followup-spec.md) | — (approved by owner 22 Nov) | Vincent: approve follow-up, then merge or fix | no |
| 3 | api-proxy | blocked | Cloudflare account + new Claude API key with a spend limit | Vincent: accounts, key | yes |
| 4 | adherence-review | ready | why-this-weight shipped | — | no |
| 5 | circles | blocked | google-signin shipped + Firestore enabled | Vincent: Firebase console | yes |
| 6 | roborazzi-screenshots | needs-spec | google-signin shipped | Claude writes it | no |
| 7 | one-tap-done-as-planned | needs-spec | — | Claude writes it | no |
| 8 | workout-test-tags | needs-spec | — | Claude writes it (testTags on set rows so Maestro stops using point taps) | no |
