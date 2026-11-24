# Ch5 note: api-proxy (24 Nov)

- **What was built:** a Cloudflare Worker (`backend/proxy/`, TypeScript + jose) that holds the Claude API key server-side. The app sends
  the same Messages API request with the user's Firebase ID token; the Worker verifies the token, checks a closed-beta tester list, limits
  models, size and a monthly per-user budget, then forwards to Anthropic and returns the reply unchanged. Release APKs no longer contain
  any Anthropic key (security audit row 9 fixed in source; closes when the owner deploys and revokes the old key).
- **Android:** `AiTransport` (proxy by default, direct key only for a debug build with `USE_DIRECT_KEY=true`), one forced token refresh
  on a 401, and three new messages (sign in again / closed beta / monthly limit) via two new `AiFailureReason` values.
- **Hybrid boundary unchanged:** the proxy adds no AI logic, maths or data; a JVM test proves the proxy request body is byte-identical
  to the direct one, so token pruning (Ch4) still holds.
- **Tests:** Worker 39 vitest tests (JWT: wrong aud/iss, expired, unverified email, bad signature, alg none; allowlist; body checks;
  budget at each boundary; UTC month change; no secrets in logs), no network (locally generated RSA keys). Android JVM 1718 (+21).
- **Evidence:** release `BuildConfig.CLAUDE_API_KEY = ""` and a release-APK dex scan for `sk-ant-` (report §3).
- **No new screen:** only error wording changed, so no Maestro spec flow; the smoke flows were re-run (report §3).
- **Report impact:** Ch4 architecture diagram gains the proxy box between the app and Anthropic; Ch5 security section and the
  limitations list (the "key in the APK" trade-off becomes "fixed, pending deploy").
