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
- A 401 from Anthropic itself (bad Worker secret) also triggers the one token refresh, then AUTH. Harmless; noted.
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
(after "go")
