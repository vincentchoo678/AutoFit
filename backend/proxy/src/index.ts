// AutoFit API proxy (api-proxy spec §1): checks who is calling and what they send, then forwards the SAME request to
// Anthropic with the server-side key. No AI logic, no maths, no stored data beyond per-user monthly counters.
import type { JWTVerifyGetKey } from 'jose';
import { GOOGLE_JWKS_URL, KeyFetchError, cachedRemoteKeys, verifyFirebaseToken, type VerifiedUser } from './auth';
import { MAX_BODY_BYTES, addUsage, budgetExceeded, checkBody, monthKey, parseAllowedModels, parseLimit, parseUsage } from './validate';

const ANTHROPIC_URL = 'https://api.anthropic.com/v1/messages';
const ANTHROPIC_VERSION = '2023-06-01';
const DEFAULT_CALL_LIMIT = 60;
const DEFAULT_INPUT_TOKEN_LIMIT = 600000;

/** The two KV calls the proxy needs; Cloudflare's KVNamespace satisfies it. */
export interface Kv {
  get(key: string): Promise<string | null>;
  put(key: string, value: string): Promise<void>;
}

export interface Env {
  /** email (lower-case) -> { label, addedAt }. Removing a key revokes access. */
  TESTERS: Kv;
  /** `<uid>:<yyyy-mm>` -> { input, output, calls }. */
  USAGE: Kv;
  /** Worker secret, never in wrangler.toml. */
  ANTHROPIC_API_KEY: string;
  FIREBASE_PROJECT_ID: string;
  ALLOWED_MODELS: string;
  MONTHLY_CALL_LIMIT?: string;
  MONTHLY_INPUT_TOKEN_LIMIT?: string;
}

export interface Deps {
  getKey: JWTVerifyGetKey;
  fetchUpstream: (input: string, init: RequestInit) => Promise<Response>;
  now: () => Date;
  log: (line: string) => void;
}

const jsonError = (status: number, error: string) =>
  new Response(JSON.stringify({ error }), { status, headers: { 'content-type': 'application/json' } });

/** First 8 hex chars of sha256(uid): lets the owner tell users apart in logs without logging who they are. */
async function uidTag(uid: string): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(uid));
  return Array.from(new Uint8Array(digest).slice(0, 4), (b) => b.toString(16).padStart(2, '0')).join('');
}

function usageFrom(body: string): { input: number; output: number } | null {
  try {
    const u = (JSON.parse(body) as { usage?: { input_tokens?: unknown; output_tokens?: unknown } }).usage;
    if (!u) return null;
    return { input: Number(u.input_tokens) || 0, output: Number(u.output_tokens) || 0 };
  } catch {
    return null;
  }
}

export function createHandler(deps: Deps) {
  // Logs carry only route, status, the uid tag and token counts: never bodies, tokens, emails or the key.
  const logLine = (fields: Record<string, unknown>) => deps.log(JSON.stringify(fields));

  async function messages(request: Request, env: Env): Promise<Response> {
    const route = 'POST /v1/messages';
    const auth = request.headers.get('authorization') ?? '';
    const token = auth.startsWith('Bearer ') ? auth.slice('Bearer '.length).trim() : '';
    let user: VerifiedUser | null = null;
    try {
      user = token ? await verifyFirebaseToken(token, env.FIREBASE_PROJECT_ID, deps.getKey) : null;
    } catch (e) {
      // Still fails closed (nothing is forwarded); 503 tells the app it is a server problem, not a bad sign-in.
      logLine({ route, status: 503, stage: e instanceof KeyFetchError ? 'google_keys' : 'auth' });
      return jsonError(503, 'auth_unavailable');
    }
    if (user === null) {
      logLine({ route, status: 401 });
      return jsonError(401, 'token_invalid');
    }
    const tag = await uidTag(user.uid);

    let tester: string | null;
    try {
      tester = await env.TESTERS.get(user.email);
    } catch {
      logLine({ route, status: 503, uid: tag, stage: 'testers_get' });
      return jsonError(503, 'storage_unavailable');
    }
    if (tester === null) {
      logLine({ route, status: 403, uid: tag });
      return jsonError(403, 'not_a_tester');
    }

    // Refuse an oversized body before reading it; checkBody still measures the real bytes.
    if (Number(request.headers.get('content-length') ?? 0) > MAX_BODY_BYTES) {
      logLine({ route, status: 400, uid: tag });
      return jsonError(400, 'request_not_allowed');
    }
    const raw = await request.text();
    if (!checkBody(raw, parseAllowedModels(env.ALLOWED_MODELS))) {
      logLine({ route, status: 400, uid: tag });
      return jsonError(400, 'request_not_allowed');
    }

    const key = monthKey(user.uid, deps.now());
    let storedUsage: string | null;
    try {
      storedUsage = await env.USAGE.get(key);
    } catch {
      logLine({ route, status: 503, uid: tag, stage: 'usage_get' });
      return jsonError(503, 'storage_unavailable');
    }
    const used = parseUsage(storedUsage);
    if (storedUsage !== null && used === null) logLine({ route, uid: tag, stage: 'usage_unreadable' }); // counted from zero again
    const limits = {
      calls: parseLimit(env.MONTHLY_CALL_LIMIT, DEFAULT_CALL_LIMIT),
      inputTokens: parseLimit(env.MONTHLY_INPUT_TOKEN_LIMIT, DEFAULT_INPUT_TOKEN_LIMIT),
    };
    if (budgetExceeded(used, limits)) {
      logLine({ route, status: 429, uid: tag, calls: used?.calls, input: used?.input });
      return jsonError(429, 'monthly_limit');
    }

    let upstream: Response;
    let replyBody: string;
    try {
      upstream = await deps.fetchUpstream(ANTHROPIC_URL, {
        method: 'POST',
        headers: { 'x-api-key': env.ANTHROPIC_API_KEY, 'anthropic-version': ANTHROPIC_VERSION, 'content-type': 'application/json' },
        body: raw,
      });
      replyBody = await upstream.text();
    } catch {
      logLine({ route, status: 502, uid: tag });
      return jsonError(502, 'upstream_unreachable');
    }

    // Every successful reply counts as one call, with its tokens when Anthropic reports them.
    let billed: { input: number; output: number } | null = null;
    if (upstream.ok) {
      billed = usageFrom(replyBody);
      if (billed === null) logLine({ route, uid: tag, stage: 'usage_missing' });
      try {
        // KV is eventually consistent, so two parallel calls can overshoot slightly; accepted in the spec.
        await env.USAGE.put(key, JSON.stringify(addUsage(used, billed?.input ?? 0, billed?.output ?? 0)));
      } catch {
        // The reply is already paid for: hand it to the user and log the missed count rather than throw it away.
        logLine({ route, uid: tag, stage: 'usage_put' });
      }
    }
    logLine({ route, status: upstream.status, uid: tag, input: billed?.input, output: billed?.output });

    return new Response(replyBody, {
      status: upstream.status,
      headers: { 'content-type': upstream.headers.get('content-type') ?? 'application/json' },
    });
  }

  return {
    async fetch(request: Request, env: Env): Promise<Response> {
      const path = new URL(request.url).pathname;
      if (request.method === 'GET' && path === '/health') return new Response('ok');
      if (request.method === 'POST' && path === '/v1/messages') return messages(request, env);
      return new Response('not found', { status: 404 });
    },
  };
}

export default createHandler({
  getKey: cachedRemoteKeys(GOOGLE_JWKS_URL),
  fetchUpstream: (input, init) => fetch(input, init),
  now: () => new Date(),
  log: (line) => console.log(line),
});
