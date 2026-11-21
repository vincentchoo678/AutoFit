# Spec: api-proxy (move the Claude API key out of the APK, before any outside tester)

Save as `docs/api-proxy-spec.md`. Run with `/implement-spec docs/api-proxy-spec.md`.
Report to `docs/reports/api-proxy-report.md`.

**Why:** today `CLAUDE_API_KEY` ships in the APK via `BuildConfig` (accepted FYP trade-off). Anyone with the APK can extract it and
spend the owner's credits. Before the Android closed beta (condo + friends, Google Play closed test) and any iOS build, release builds
must contain NO Anthropic key. **Run order (post-report sprint):** 1 google-signin -> 2 api-proxy -> 3 adherence-review -> 4 circles.

## 0. Ground rules
- Follow `CLAUDE.md`. Do NOT change model strings in `ClaudeAiClient.kt`. Do NOT read `local.properties`. No test calls the network.
- The hybrid boundary is unchanged: the proxy forwards the SAME requests the app sends today. It adds no AI logic, no maths, no data.
- Token pruning (CLAUDE.md 3.1) is unchanged; the proxy must never log request or response bodies.
- Smallest change. No new Android dependencies (OkHttp already present).
- Plan first: list every place that reads `BuildConfig.CLAUDE_API_KEY`, every AI call site, and where small app settings are stored today
  (and whether that store is excluded from backup, as nfr-release / NFR-04 set up).

## 1. The proxy (new folder `backend/proxy/`, Cloudflare Worker, TypeScript)
**Requires `google-signin`.** The owner already has a Cloudflare account and `autofitmy.com`. Route: `https://api.autofitmy.com/*`.
Auth = the user's **Firebase ID token** (from Google sign-in). No invite codes.
- `POST /v1/messages` with `Authorization: Bearer <Firebase ID token>`:
  - Verify the JWT with Google's public keys (`https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com`,
    cached per `Cache-Control`), RS256, `aud == FIREBASE_PROJECT_ID`, `iss == https://securetoken.google.com/<FIREBASE_PROJECT_ID>`,
    not expired, non-empty `sub`, `email_verified == true`. Use the `jose` library. Any failure: 401 `{ "error": "token_invalid" }`.
  - **Beta allowlist:** the token's email must be a key in KV `TESTERS` (email -> `{ "label", "addedAt" }`, lower-case). Not listed:
    403 `{ "error": "not_a_tester" }`. Removing the key revokes access.
  - Body checks (400 `{ "error": "request_not_allowed" }`): `model` in env `ALLOWED_MODELS` (comma-separated, the two strings in
    `ClaudeAiClient.kt`), `max_tokens` <= 8192, no `stream: true`, no `tools`, body <= 200 KB.
  - Monthly budget per uid (`sub`) in KV `USAGE` (`<uid>:<yyyy-mm>` -> `{ input, output, calls }`): if `calls >= MONTHLY_CALL_LIMIT`
    (default 60) or `input >= MONTHLY_INPUT_TOKEN_LIMIT` (default 600000) -> 429 `{ "error": "monthly_limit" }`. After the upstream
    reply add `usage.input_tokens`, `usage.output_tokens`, 1 call. (KV is eventually consistent; a small overshoot is acceptable.)
  - Forward to `https://api.anthropic.com/v1/messages` with `x-api-key: env.ANTHROPIC_API_KEY` (Worker secret),
    `anthropic-version: 2023-06-01`, `content-type: application/json`. Return upstream status and body unchanged.
  - Never log bodies, tokens, emails or the key. Log only route, status, the first 8 chars of sha256(uid), usage numbers.
- `GET /health` -> 200 `ok`. Anything else: 404.
- Admin: testers are added/removed with `wrangler kv key put/delete --binding TESTERS`, documented in `backend/proxy/README.md`.

Files: `backend/proxy/src/index.ts`, `src/auth.ts` (JWT verification, injectable key fetcher), `src/validate.ts` (pure: body checks,
budget decision, month key), `wrangler.toml` (KV `TESTERS`, `USAGE`; route; vars `FIREBASE_PROJECT_ID`, `ALLOWED_MODELS`, limits;
NO secrets), `package.json`, `README.md`, tests `test/*.test.ts` (vitest; JWT tests use a locally generated RSA key pair and a fake
key fetcher, no network). `backend/proxy/.gitignore`: `node_modules/`, `.wrangler/`, `.dev.vars`.

## 2. Android changes
- `BuildConfig.AI_BASE_URL` (default `https://api.autofitmy.com`, override with `AI_BASE_URL` in `local.properties`).
- **Release builds:** `CLAUDE_API_KEY` is NOT compiled in (empty). Debug builds use the direct key ONLY when `local.properties` sets
  `USE_DIRECT_KEY=true` (owner testing, FYP evaluation scripts); otherwise debug uses the proxy too.
- `ClaudeAiClient` (proxy mode): URL `AI_BASE_URL + "/v1/messages"`, header `Authorization: Bearer <idToken>` from
  `AuthRepository.idToken(forceRefresh = false)`, no `x-api-key`. On 401 retry ONCE with `forceRefresh = true`. Direct mode unchanged.
  Request bodies, retries, schema fallback, model strings: unchanged.
- Signed out: no AI call; the AI action routes to the Sign-in screen (google-signin).
- Error mapping (existing `AiFailureReason`): 401 after refresh -> AUTH ("Please sign in again."); 403 `not_a_tester` -> AUTH
  ("AutoFit is in a closed beta. Email hello@autofitmy.com to join."); 429 `monthly_limit` -> RATE_LIMITED ("You've used this
  month's AI routines. Your workouts still adapt as normal."); 400 `request_not_allowed` -> INVALID_RESPONSE (debug log only).
- Everything local keeps working offline and signed out, as today.

## 3. Tests
- Worker (vitest): valid JWT passes; wrong aud / iss / expired / unverified email / bad signature -> 401; not in TESTERS -> 403;
  allowlist and body checks; budget at each limit boundary; month key at month change (UTC).
- Android JVM: URL and headers per mode (fake transport); release config has an empty key; 401 -> one forced refresh then AUTH;
  403 and 429 messages; signed out -> no network call; payload pruning test unchanged.

## 4. Verification and report
Build, unit and instrumented tests, real counts, do not commit. Also `npx vitest run` in `backend/proxy/` if Node is installed
(report if it is not). Report: files, the request flow diagram (text), limits chosen, what the owner must do to deploy (below),
and a **Write-up** section for design-changes.md (the API key no longer ships in release builds; update the security-audit finding).

## 5. Owner deploy checklist (manual, not part of the agent's work)
1. Anthropic Console: create a NEW API key just for the beta; set a monthly spend limit on the workspace.
2. `cd backend/proxy && npm install && npx wrangler login` (AutoFit Gmail's Cloudflare account).
3. `npx wrangler kv namespace create TESTERS` and `USAGE`; paste the ids into `wrangler.toml`; set `FIREBASE_PROJECT_ID`.
4. `npx wrangler secret put ANTHROPIC_API_KEY` (paste the beta key; never into a file).
5. `npx wrangler deploy`; add the `api.autofitmy.com` custom domain to the Worker in the Cloudflare dashboard.
6. Add each tester: `npx wrangler kv key put --binding TESTERS "friend@gmail.com" '{"label":"Ali, condo"}'` (lower-case email).
7. `curl https://api.autofitmy.com/health` -> ok. Release build, sign in with a listed account, generate a routine.
8. Revoke the OLD key that shipped in earlier APKs.
9. Update CLAUDE.md section 4 ("The Claude API key ships in the APK") and section 5 to describe the proxy.
