# Spec queue

Read by `/run-queue` and `/ship-spec`. Order approved by the owner on 22 Nov (D1); night plan 22 Nov (`claude/overnight-strategy`). Rows 8, 9, 7, 6, 10, 11 approved by the owner 22 Nov 22:10.
Owner merges every ship card (D3). Overnight mode stacks branches; the morning merge train merges them in order (ff-only).
Statuses: `needs-spec` → `awaiting-approval` → `ready` → `running` → `review` → `shipped`; or `blocked` / `stopped`.
Only `ready` rows whose gate is met are run. One spec at a time on the app; `api-proxy` may run in its own worktree.

| # | Spec | Status | Gate before start | Owner action needed | plan-review |
|---|------|--------|-------------------|---------------------|-------------|
| 0 | beginner-red-hold (+ ui follow-up) | shipped (57cad07) | — | — | no |
| 2 | why-this-weight | shipped | — | — | no |
| 8 | workout-test-tags | running | — | — | no |
| 9 | maestro-smoke-suite | ready | workout-test-tags shipped | — | no |
| 7 | done-as-planned | ready | — | — | no |
| 6 | roborazzi-screenshots | ready | — | — | no |
| 10 | evidence-pack | ready | the specs above shipped or in review | — | no |
| 11 | ui-ux-review | ready | the specs above shipped or in review | — | no |
| 1 | google-signin | blocked | Firebase Auth: Email/Password ON, enumeration protection ON, password policy and templates (google-signin-spec §6) | Vincent: Firebase console | yes |
| 3 | api-proxy | blocked | Cloudflare account + new Claude API key with a spend limit | Vincent: accounts, key | yes |
| 4 | adherence-review | blocked | api-proxy shipped (its spec makes an AI call via data/ai/; spec says "after the API-key proxy") | — | yes |
| 5 | circles | blocked | google-signin shipped + Firestore enabled | Vincent: Firebase console | yes |
