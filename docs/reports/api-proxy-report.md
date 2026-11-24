# api-proxy report

stacked on: spec/queue-profile-today-polish (333a4e3, queue-only commit on top of master 9eb76c6)

## 1. Plan (plan-review: yes; owner "go" 24 Nov 19:00: Q1 A, Q2 A, Q3 A (owner sets up hello@autofitmy.com forwarding in Cloudflare Email Routing), Q4 key at deploy)

### 1.1 What the code does today (survey the spec asks for)
- `BuildConfig.CLAUDE_API_KEY` is read in ONE place: `data/ai/ClaudeAiClient.kt:50` (constructor default). It is compiled in by
  `app/build.gradle.kts:38` for every build type, from `local.properties` `CLAUDE_API_KEY`.
- One HTTP call site: `ClaudeAiClient.callClaude` (`:124`, `x-api-key` header, `ANTHROPIC_MESSAGES_URL`). Both jobs go through it:
  routine generation (`CloudAiRepositoryImpl.generateRoutine` -> `aiClient.generateRoutine`, also the debug evaluation path) and
  swap suggestions (`ClaudeSwapAiService` -> `substituteExercise`). Wired once: `AutoFitApplication.kt:212` `ClaudeAiClient()`.
- HTTP status mapping: `data/ai/AiErrorMapping.kt` `mapHttpStatus` (401/403 -> AUTH, 429 -> RATE_LIMITED, 5xx -> SERVER).
  Wording: `presentation/common/AiErrorMessages.kt` (one message per `AiFailureReason`).
- Auth: `domain/auth/AuthRepository.idToken(forceRefresh)` already exists (google-signin). `FirebaseAuthRepository` asks Firebase each
  time (never cached). Debug `DebugSwitchingAuthRepository` returns `Failure` for the fake user.
- Signed out: `AuthGate.SIGN_IN` already covers the whole app, so no AI screen is reachable signed out. The client still guards:
  no token -> no network call -> AUTH.
- Small settings: SharedPreferences files, all excluded from cloud backup (`res/xml/data_extraction_rules.xml`, NFR-04). This spec
  stores nothing new (the ID token is never stored; the base URL is a BuildConfig constant).
- Node v26.13.0 / npm 12.2.1 are installed, so `npx vitest run` can run.

### 1.2 Files and order
1. **Worker tests first** (`backend/proxy/test/auth.test.ts`, `validate.test.ts`, `index.test.ts`): vitest, local RSA key pair via
   `jose.generateKeyPair`, fake key fetcher, fake KV, fake `fetch` for upstream. No network.
2. **Worker** `backend/proxy/`: `src/validate.ts` (pure: body checks, budget decision, UTC month key, log line hash), `src/auth.ts`
   (jose `jwtVerify` with an injectable key getter; default `createRemoteJWKSet` on the securetoken JWK URL, which honours
   Cache-Control), `src/index.ts` (routes `/health`, `POST /v1/messages`, 404; logs route, status, sha256(uid)[0..8], usage only),
   `wrangler.toml` (route `api.autofitmy.com/*`, KV `TESTERS` + `USAGE` with placeholder ids, vars `FIREBASE_PROJECT_ID` (the
   public project id from `app/google-services.json`), `ALLOWED_MODELS` (the two strings copied from `ClaudeAiClient.kt`, which is
   not edited), `MONTHLY_CALL_LIMIT=60`, `MONTHLY_INPUT_TOKEN_LIMIT=600000`; no secrets), `package.json` + lock, `.gitignore`,
   `README.md` (deploy checklist §5, tester add/remove commands).
   Budget: usage is added only after a 2xx upstream reply that carries `usage`.
3. **Android JVM tests first**: `ClaudeAiClientProxyTest` (OkHttp `MockWebServer` or a fake `Call.Factory`): proxy URL and
   `Authorization: Bearer`, no `x-api-key`; direct mode unchanged; 401 -> exactly one `forceRefresh = true` retry then AUTH;
   403 `not_a_tester` and 429 `monthly_limit` mapping and messages; 400 `request_not_allowed` -> INVALID_RESPONSE; no token ->
   zero requests. `AiConfigTest`: release config has an empty key (pure function that builds the config from flags).
   Existing payload-pruning tests stay untouched.
4. **Android**: `app/build.gradle.kts` (`AI_BASE_URL` default `https://api.autofitmy.com`, overridable; `USE_DIRECT_KEY`;
   `CLAUDE_API_KEY` compiled in only for debug AND `USE_DIRECT_KEY=true`, empty otherwise, release always empty),
   `ClaudeAiClient` (new `AiTransport` mode: Direct(key) / Proxy(baseUrl, tokenProvider); request body, retries, schema fallback and
   model strings unchanged), `AiErrorMapping` (body-aware mapping for the proxy error codes), `AiErrorMessages` (new wording),
   `AutoFitApplication` (wire the mode + `authRepository::idToken`).
5. Docs: report, ch5 note, design-changes entry, next free DC number (profile-today-polish also names DC 35; whichever ships second takes the next number) (key no longer in release builds; security-audit finding updated),
   PROJECT_STATE line 41, README setup. CLAUDE.md §4/§5 are owner checklist step 9 (after deploy), so left as is unless you say so.

### 1.3 Gates
Build + unit; `npx vitest run`; androidTest: no new class (nothing on screen changes except error text; the proxy cannot be reached
from the emulator before deploy), so the existing AI-related instrumented tests via fresh-test; Maestro: diff touches `data/`, so the
smoke flows one at a time in the foreground (owner instruction) plus smoke-today; no spec flow (no owner checklist, AI generation is
never run in Maestro). Review: spec-reviewer on opus + pr-review-toolkit test-coverage and silent-failure agents.

### 1.4 Risks
- After merge, a debug build with `CLAUDE_API_KEY` but no `USE_DIRECT_KEY=true` goes through the proxy; before the proxy is deployed,
  AI calls then fail with NETWORK/AUTH. Owner action: add `USE_DIRECT_KEY=true` to local.properties to keep testing as today.
- The debug fake user (Maestro, demo) has no Firebase token, so AI fails with AUTH in proxy mode. Same fix (`USE_DIRECT_KEY=true`).
- A 401 from Anthropic itself (bad Worker secret) ends as AUTH ("Please sign in again."). Fixed in round 1: it no longer triggers the
  token refresh (retry only on `token_invalid`).
- KV is eventually consistent: a small budget overshoot is possible (accepted in the spec).

### 1.5 Questions for the owner (answer with "go" plus letters; defaults in bold)
- **Q1 data/ai/ edits.** The autopilot rules forbid touching `data/ai/`; this spec must edit `ClaudeAiClient.kt` (transport and headers
  only) and `AiErrorMapping.kt`. Model strings, prompts, payloads and parsing stay byte-identical. **A: allowed for this spec.** B: stop.
- **Q2 distinct messages.** The spec maps 401 and 403 both to AUTH and 429 to RATE_LIMITED, but wants different texts for each.
  **A: add two values to the domain enum `AiFailureReason`: `NOT_A_TESTER` and `MONTHLY_LIMIT`** (exhaustive `when`s show every
  place; AUTH = "Please sign in again.", RATE_LIMITED keeps its busy text for upstream 429s). B: keep the enum, add an optional
  detail code on `AiOutcome.Failure`. A changes the AUTH text: an assertion on that text would be updated as a pre-approved
  UI-text edit (spec line quoted in the report).
- **Q3 contact address.** The 403 text says "Email hello@autofitmy.com to join." Does that mailbox exist? **A: use it as written.**
  B: give another address.
- **Q4 Claude API key.** Not needed to build or test anything here (no test calls the network). Create it at deploy step 1 (README),
  after you merge; you paste it only into `npx wrangler secret put ANTHROPIC_API_KEY`, never into a file or this chat.

## 2. Changes

### 2.1 Request flow
```
App (signed in)                          api.autofitmy.com (backend/proxy, Cloudflare Worker)            Anthropic
ClaudeAiClient, AiTransport.Proxy
  idToken(false) -> AuthResult
    Failure(OFFLINE) -> NETWORK, no call
    Failure(other)   -> AUTH, no call
  POST /v1/messages ------------------->  1 verify Firebase ID token (RS256, aud, iss, exp, sub,
  Authorization: Bearer <ID token>          email_verified; Google keys cached per max-age)   -> 401 token_invalid
  same body as the direct mode                                    keys unavailable            -> 503 auth_unavailable
                                          2 TESTERS has the email?                            -> 403 not_a_tester
                                          3 body: model allowed, max_tokens <= 8192,
                                            no stream, no tools, <= 200 KB                    -> 400 request_not_allowed
                                          4 USAGE <uid>:<yyyy-mm> < 60 calls, < 600,000 input -> 429 monthly_limit
                                            (KV read fails                                    -> 503 storage_unavailable)
                                          5 forward, x-api-key = Worker secret ------------------------->  /v1/messages
  <------------------------------------   6 status + body unchanged  <-----------------------------------
                                            2xx: USAGE += tokens, +1 call (unreachable -> 502 upstream_unreachable)
  401 token_invalid -> idToken(true), ONE retry; still 401 -> AUTH "Please sign in again."
  403 not_a_tester -> NOT_A_TESTER  "AutoFit is in a closed beta. Email hello@autofitmy.com to join."
  429 monthly_limit -> MONTHLY_LIMIT "You've used this month's AI routines. Your workouts still adapt as normal."
  400 request_not_allowed -> INVALID_RESPONSE; 5xx -> SERVER; other 429 -> RATE_LIMITED (busy text, unchanged)
```

### 2.2 Files
- Worker (new, `backend/proxy/`): `src/index.ts` (routes, order of checks, forwarding, usage, logging), `src/auth.ts` (jose `jwtVerify`,
  `cachedRemoteKeys` honouring Cache-Control, `KeyFetchError`), `src/validate.ts` (pure: body checks, budget, UTC month key, config
  parsing), `wrangler.toml` (custom domain `api.autofitmy.com`, KV placeholders, vars, no secrets), `package.json` + lock (jose; dev:
  vitest, typescript, wrangler), `tsconfig.json`, `.gitignore`, `README.md` (flow, limits, deploy checklist, tester add/remove/list),
  `test/{auth,validate,index}.test.ts`, `test/helpers.ts`.
- Android: `app/build.gradle.kts` (`AI_BASE_URL`, `USE_DIRECT_KEY`, key only in the debug opt-in), `data/ai/AiTransport.kt` (new:
  `Direct` / `Proxy`, `selectAiTransport`), `data/ai/ClaudeAiClient.kt` (`transport` replaces `apiKey`; `buildRequest`, one refresh on
  `token_invalid`, offline token -> NETWORK, cancellation rethrown; request body, schema fallback, parsing and model strings unchanged),
  `data/ai/AiErrorMapping.kt` (`mapHttpError`, `isProxyTokenInvalid`), `domain/model/AiOutcome.kt` (`NOT_A_TESTER`, `MONTHLY_LIMIT`),
  `presentation/common/AiErrorMessages.kt` (3 texts), `domain/evaluation/RunAiEvaluationUseCase.kt` + `EvalModels.kt` (stop on the two
  new reasons), `domain/common/AutoFitConstants.kt` (comment only: 8192 cross-reference), `AutoFitApplication.kt` (wiring).
- Tests: `ProxyTransportTest.kt` (new, 25), `BuildConfigKeyTest.kt` (new, 3), `AiErrorMessagesTest.kt` (+2), `RunAiEvaluationTest.kt` (+1).
- Docs: `docs/report/design-changes.md` DC 35, `docs/reports/security-audit.md` (update section P1-P5), `docs/PROJECT_STATE.md`,
  `README.md` setup, `docs/report/ch5-notes/api-proxy.md`.

### 2.3 Limits chosen
60 AI calls and 600,000 input tokens per user per UTC month (spec defaults; a routine is 1-3 calls, a swap is 1). max_tokens <= 8192
(= `AI_MAX_TOKENS_ROUTINE`), body <= 200 KB, the two model strings from `ClaudeAiClient.kt` only. The Anthropic workspace spend limit
(owner, deploy step 1) is the hard ceiling; KV is eventually consistent, so two parallel calls can overshoot a limit slightly.

### 2.4 Choices beyond the spec
- Two new `AiFailureReason` values (owner Q2 A).
- A release build never selects the direct key, even if one were compiled in (`selectAiTransport` needs `isDebug`).
- The forced refresh runs only for the proxy's own `401 {"error":"token_invalid"}`, not for any 401: an Anthropic 401 passed through
  (bad Worker secret) cannot be fixed by a new user token (silent-failure review #2, app side only; the Worker still returns upstream
  status unchanged as the spec says). Such a 401 still shows "Please sign in again."; it is an owner misconfiguration caught by deploy
  step 7.
- Offline while fetching or refreshing the token -> NETWORK (offline text), not AUTH (silent-failure #1).
- Worker answers not in the spec: `503 auth_unavailable` (Google keys unreachable; still fails closed), `503 storage_unavailable` (KV read
  failed), `502 upstream_unreachable`. The app maps all of them to SERVER. A failed usage write still returns the paid reply and is logged.
- Every successful reply counts one call even without a `usage` block; an unreadable usage record is logged and counted from zero again
  (documented fail-open, tested).
- Google keys cached for the Cache-Control max-age by a small local fetcher (jose's remote key set ignores that header).
- Oversized bodies are refused on `Content-Length` before being read (checkBody still measures the real bytes).
- `request_not_allowed` stays INVALID_RESPONSE as the spec says (silent-failure #6 suggested SERVER; not taken).

### 2.5 Pre-approved test edits (CLAUDE.md §8)
- `app/src/test/java/com/autofit/data/ai/ClaudeAiClientTest.kt:83` and `:111`: `apiKey = "test-key"` -> `transport = AiTransport.Direct("test-key")`.
  Signature-only (the constructor parameter the spec replaces).
- No assertion on the old AUTH text existed; the new AUTH text is from spec §2: "401 after refresh -> AUTH ("Please sign in again.")".

## 3. Gates (real output, filtered)

| Gate | Result |
|---|---|
| Build + unit `.\gradlew.bat assembleDebug testDebugUnitTest` | `BUILD SUCCESSFUL in 3m 8s`; JUnit XML: **1728 tests, 0 failed** (master 1697, **+31**) on the round-2 tree |
| Worker `npx vitest run` (backend/proxy) | `Test Files 3 passed (3)`, `Tests 47 passed (47)` (round 2); no network |
| Worker `npx tsc --noEmit` | clean |
| Worker `npx wrangler deploy --dry-run` | bundles: `Total Upload: 38.13 KiB / gzip: 10.58 KiB`; bindings TESTERS, USAGE (placeholder ids), vars as in wrangler.toml; nothing deployed, no login |
| androidTest `fresh-test.ps1 -Class com.autofit.ui.SmokeTest` (AutoFit_Fresh) | `OK (57 tests)`, `PASS: 57 tests` (log `docs/reports/test-runs/2026-11-24_1906-SmokeTest.txt`). No spec class: nothing on screen changes except error text, and the proxy is not deployed |
| Release BuildConfig | `CLAUDE_API_KEY = ""`, `USE_DIRECT_KEY = false`, `AI_BASE_URL = "https://api.autofitmy.com"` |
| Release APK scan (`assembleRelease`, unzip, `grep -rla -F sk-ant-`) | **0 files** contain `sk-ant-`; `api.autofitmy.com` present. Control: the debug APK (owner's local.properties has `USE_DIRECT_KEY=true`) does contain it, so the scan works. Value never printed |
| Maestro (no spec flow: no owner checklist, AI is never run in Maestro) | debug build installed with `adb -s emulator-5554 install -r` (AutoFit_Fresh by AVD name). One flow at a time, foreground: smoke-today PASS, smoke-checkin PASS (179 s), smoke-readiness-matrix PASS (378 s). smoke-history: **stopped by Claude Code for low system memory** (not a test failure; 1.8 GB free of 16 GB); Gradle daemons stopped, owner notified |

## 4. Review
- Round 1 (24 Nov ~19:20): spec-reviewer (opus) FIX-NEEDED (1 must-fix: release key test; 3 should-fix: report, README, docs; 8 notes),
  pr-test-analyzer (1 critical: build-key guard; 6 improvements), silent-failure-hunter (3 high, 4 medium). Handled in 83c5396:
  - release key: `BuildConfigKeyTest` (gradle wiring + BuildConfig consistency) and the release dex scan above;
  - offline token -> NETWORK; retry only on `token_invalid`; cancellation rethrown; tests for retry failures (IOException -> NETWORK,
    403 after refresh -> NOT_A_TESTER), offline before/after, upstream 401 not retried;
  - Worker: 503 auth_unavailable (Google keys) and storage_unavailable (KV read), 502 on unreadable upstream body, usage write failure
    still returns the reply, every 2xx counts a call, corrupt usage logged; tests for each, logs checked on 401/403/400/429, HS256
    algorithm confusion; Content-Length early reject;
  - docs: README, PROJECT_STATE, security-audit update, EvalModels comment, 8192 cross-reference;
  - not taken: Worker remapping upstream 401/403 (spec says unchanged; app-side retry fix only), `request_not_allowed` -> SERVER (spec
    says INVALID_RESPONSE), FQN style in AutoFitApplication (matches the file), `docs/reports/current-routine-prompt.md` (dated snapshot,
    already stale before this spec).
- Round 2 (opus): FIX-NEEDED, 1 should-fix + 5 notes, all fixed: PROJECT_STATE known-gaps item 3 (no longer "ships in the APK");
  `ClaudeAiClient` peeks only at a proxy 401 and closes the response if the peek throws; `auth.ts` comment (503, not 401);
  Content-Length early-reject test; risk 1.4 marked fixed; this section and the quoted Gradle line. Re-run: vitest 47/47, unit 1728/0.
  Fix loop ends here (2 rounds); no open findings.

## 5. Could not verify
- The proxy against the real Cloudflare/Google/Anthropic services (not deployed; owner deploy checklist, `backend/proxy/README.md`).
- A real signed-in AI call in proxy mode on a device (needs the deployed proxy and a tester entry).
- Remaining smoke flows after smoke-history (low memory); per the owner's rule (24 Nov memory note) the full suite runs at the end of
  the day, and only smoke-swap-offline is also on the AI path.

## 6. KMP rules line
Domain changes are pure Kotlin (`AiFailureReason` values, evaluation stop set); no android.*/androidx.* in domain.

## 7. Write-up
- design-changes: **DC 35** added to `docs/report/design-changes.md` (API key moved behind a proxy). profile-today-polish (queued next)
  names DC 35 in its spec, so it takes **DC 36**.
- security audit: "Update 24 Nov, api-proxy" (P1-P5) in `docs/reports/security-audit.md`; row 9 / 3a fixed in source, closes after deploy.
- Owner after merge: deploy checklist `backend/proxy/README.md` steps 1-9 (new Anthropic key with spend limit, KV ids, secret, deploy,
  testers, health check, revoke the old key, then CLAUDE.md §4/§5). hello@autofitmy.com forwarding (Cloudflare Email Routing).
