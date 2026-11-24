# AutoFit API proxy (Cloudflare Worker)

Keeps the Anthropic API key off the phone. The app sends the SAME Messages API request it used to send directly, with the
user's Firebase ID token instead of a key; the Worker checks the caller and the request, then forwards it to Anthropic with a
server-side key. It adds no AI logic, no maths and stores nothing except per-user monthly counters (spec: `docs/api-proxy-spec.md`).

```
App (signed in) --POST /v1/messages, Authorization: Bearer <Firebase ID token>--> api.autofitmy.com (this Worker)
  1. verify the token (Google public keys, RS256, aud/iss = Firebase project, not expired, sub, email_verified)  -> 401 token_invalid
  2. email in KV TESTERS?                                                                                   -> 403 not_a_tester
  3. body: allowed model, max_tokens <= 8192, no stream, no tools, <= 200 KB                                -> 400 request_not_allowed
  4. KV USAGE <uid>:<yyyy-mm> under 60 calls and 600,000 input tokens?                                      -> 429 monthly_limit
  5. forward to https://api.anthropic.com/v1/messages with x-api-key (Worker secret)  -> status + body returned unchanged
  6. after a successful reply: add usage.input_tokens, usage.output_tokens and 1 call to USAGE
GET /health -> ok.  Anything else -> 404.
```

Logs hold only the route, status, the first 8 hex chars of sha256(uid) and token counts. Never bodies, tokens, emails or the key.

## Limits (wrangler.toml `[vars]`)
| Var | Default | Meaning |
|---|---|---|
| `MONTHLY_CALL_LIMIT` | 60 | AI calls per user per UTC month (a routine is 1-3 calls, a swap 1) |
| `MONTHLY_INPUT_TOKEN_LIMIT` | 600000 | input tokens per user per UTC month |
| `ALLOWED_MODELS` | the two strings in `ClaudeAiClient.kt` | update both places together |
| `FIREBASE_PROJECT_ID` | `autofit-88888` | from `app/google-services.json` |

KV is eventually consistent, so two calls at the same moment can overshoot a limit slightly. The Anthropic workspace spend limit
is the hard ceiling.

## Develop
```
npm install
npm test            # vitest, no network: JWTs are signed with a locally generated key pair
npm run typecheck
```

## Deploy (owner, manual)
1. Anthropic Console: create a NEW API key just for the beta; set a monthly spend limit on the workspace.
2. `cd backend/proxy && npm install && npx wrangler login` (the AutoFit Gmail's Cloudflare account).
3. `npx wrangler kv namespace create TESTERS` and `npx wrangler kv namespace create USAGE`; paste the two ids into
   `wrangler.toml` (replace `REPLACE_WITH_..._ID`).
4. `npx wrangler secret put ANTHROPIC_API_KEY` and paste the beta key at the prompt (never into a file or a chat).
5. `npx wrangler deploy`. `wrangler.toml` declares `api.autofitmy.com` as a custom domain, so deploy creates it; if it does not,
   add it under Workers > autofit-proxy > Settings > Domains & Routes.
6. Add each tester (lower-case email):
   `npx wrangler kv key put --binding TESTERS --remote "friend@gmail.com" '{"label":"Ali, condo","addedAt":"2026-11-25"}'`
   Remove (revokes access at once): `npx wrangler kv key delete --binding TESTERS --remote "friend@gmail.com"`
   List: `npx wrangler kv key list --binding TESTERS --remote`
7. `curl https://api.autofitmy.com/health` prints `ok`. Build a release APK, sign in with a listed account, generate a routine.
8. Revoke the OLD key that shipped in earlier APKs (Anthropic Console).
9. Update CLAUDE.md section 4 ("The Claude API key ships in the APK") and section 5 to describe the proxy.

Usage of one tester this month: `npx wrangler kv key get --binding USAGE --remote "<uid>:2026-11"` (the uid is in Firebase
Console > Authentication).
