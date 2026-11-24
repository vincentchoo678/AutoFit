import { beforeEach, describe, expect, it } from 'vitest';
import { KeyFetchError } from '../src/auth';
import { createHandler, type Env } from '../src/index';
import { FakeKv, PROJECT, goodClaims, makeKeys, type TestKeys } from './helpers';

const URL_MSG = 'https://api.autofitmy.com/v1/messages';
const appBody = JSON.stringify({ model: 'claude-sonnet-5', max_tokens: 4000, messages: [{ role: 'user', content: 'x' }] });

interface UpstreamCall {
  url: string;
  headers: Headers;
  body: string;
}

let keys: TestKeys;
let testers: FakeKv;
let usage: FakeKv;
let upstreamCalls: UpstreamCall[];
let upstreamReply: () => Response;
let logs: string[];
let env: Env;
let handler: ReturnType<typeof createHandler>;
const now = new Date('2026-11-24T10:00:00Z');

beforeEach(async () => {
  keys = await makeKeys();
  testers = new FakeKv();
  usage = new FakeKv();
  upstreamCalls = [];
  logs = [];
  upstreamReply = () =>
    new Response(JSON.stringify({ content: [{ type: 'text', text: '{}' }], usage: { input_tokens: 1000, output_tokens: 200 } }), {
      status: 200,
      headers: { 'content-type': 'application/json' },
    });
  await testers.put('tester@example.com', JSON.stringify({ label: 'test', addedAt: '2026-11-24' }));
  env = {
    TESTERS: testers,
    USAGE: usage,
    ANTHROPIC_API_KEY: 'sk-test-secret',
    FIREBASE_PROJECT_ID: PROJECT,
    ALLOWED_MODELS: 'claude-sonnet-5,claude-haiku-4-5-20251001',
    MONTHLY_CALL_LIMIT: '60',
    MONTHLY_INPUT_TOKEN_LIMIT: '600000',
  };
  handler = createHandler({
    getKey: keys.getKey,
    fetchUpstream: async (input, init) => {
      upstreamCalls.push({ url: String(input), headers: new Headers(init?.headers), body: String(init?.body) });
      return upstreamReply();
    },
    now: () => now,
    log: (line) => logs.push(line),
  });
});

async function post(token: string | null, body = appBody): Promise<Response> {
  const headers: Record<string, string> = { 'content-type': 'application/json' };
  if (token !== null) headers.authorization = `Bearer ${token}`;
  return handler.fetch(new Request(URL_MSG, { method: 'POST', headers, body }), env);
}

describe('routes', () => {
  it('GET /health is ok', async () => {
    const res = await handler.fetch(new Request('https://api.autofitmy.com/health'), env);
    expect(res.status).toBe(200);
    expect(await res.text()).toBe('ok');
  });
  it('anything else is 404, including GET /v1/messages', async () => {
    expect((await handler.fetch(new Request('https://api.autofitmy.com/v1/models'), env)).status).toBe(404);
    expect((await handler.fetch(new Request(URL_MSG), env)).status).toBe(404);
  });
});

describe('POST /v1/messages', () => {
  it('forwards the same body with the server key and returns the upstream reply unchanged', async () => {
    const res = await post(await keys.sign(goodClaims()));
    expect(res.status).toBe(200);
    expect(await res.text()).toBe(await upstreamReply().text());
    const call = only(upstreamCalls);
    expect(call.url).toBe('https://api.anthropic.com/v1/messages');
    expect(call.body).toBe(appBody);
    expect(call.headers.get('x-api-key')).toBe('sk-test-secret');
    expect(call.headers.get('anthropic-version')).toBe('2023-06-01');
    expect(call.headers.get('content-type')).toBe('application/json');
    expect(call.headers.get('authorization')).toBeNull(); // the user's token never goes to Anthropic
  });

  it('passes an upstream error status and body through unchanged, and does not count it', async () => {
    upstreamReply = () => new Response('{"type":"error","error":{"type":"overloaded_error"}}', { status: 529 });
    const res = await post(await keys.sign(goodClaims()));
    expect(res.status).toBe(529);
    expect(await res.text()).toBe('{"type":"error","error":{"type":"overloaded_error"}}');
    expect(usage.data.size).toBe(0);
  });

  it('401 token_invalid without a bearer token or with a bad one', async () => {
    for (const res of [await post(null), await post('garbage'), await post(await keys.sign(goodClaims({ aud: 'x' })))]) {
      expect(res.status).toBe(401);
      expect(await res.json()).toEqual({ error: 'token_invalid' });
    }
    expect(upstreamCalls).toHaveLength(0);
  });

  it('401 for an unverified email', async () => {
    const res = await post(await keys.sign(goodClaims({ email_verified: false })));
    expect(res.status).toBe(401);
  });

  it('403 not_a_tester when the email is not in TESTERS; removing the key revokes access', async () => {
    const res = await post(await keys.sign(goodClaims({ email: 'stranger@example.com' })));
    expect(res.status).toBe(403);
    expect(await res.json()).toEqual({ error: 'not_a_tester' });
    testers.data.delete('tester@example.com');
    expect((await post(await keys.sign(goodClaims()))).status).toBe(403);
    expect(upstreamCalls).toHaveLength(0);
  });

  it('400 request_not_allowed for a disallowed body, before any upstream call', async () => {
    const token = await keys.sign(goodClaims());
    const bad = [
      JSON.stringify({ model: 'claude-opus-5-5', max_tokens: 10, messages: [] }),
      JSON.stringify({ model: 'claude-sonnet-5', max_tokens: 9000, messages: [] }),
      JSON.stringify({ model: 'claude-sonnet-5', max_tokens: 10, stream: true, messages: [] }),
      JSON.stringify({ model: 'claude-sonnet-5', max_tokens: 10, tools: [], messages: [] }),
      '{oops',
    ];
    for (const b of bad) {
      const res = await post(token, b);
      expect(res.status).toBe(400);
      expect(await res.json()).toEqual({ error: 'request_not_allowed' });
    }
    expect(upstreamCalls).toHaveLength(0);
  });

  it('refuses a declared Content-Length over 200 KB before reading the body', async () => {
    const res = await handler.fetch(
      {
        url: URL_MSG,
        method: 'POST',
        headers: new Headers({ authorization: `Bearer ${await keys.sign(goodClaims())}`, 'content-length': '204801' }),
        text: async () => {
          throw new Error('body must not be read');
        },
      } as unknown as Request,
      env,
    );
    expect(res.status).toBe(400);
    expect(await res.json()).toEqual({ error: 'request_not_allowed' });
    expect(upstreamCalls).toHaveLength(0);
  });

  it('counts calls and tokens per uid and month after a successful reply', async () => {
    const token = await keys.sign(goodClaims());
    await post(token);
    await post(token);
    expect(JSON.parse(usage.data.get('uid-123:2026-11')!)).toEqual({ input: 2000, output: 400, calls: 2 });
  });

  it('429 monthly_limit at the call limit, without calling upstream', async () => {
    await usage.put('uid-123:2026-11', JSON.stringify({ input: 0, output: 0, calls: 60 }));
    const res = await post(await keys.sign(goodClaims()));
    expect(res.status).toBe(429);
    expect(await res.json()).toEqual({ error: 'monthly_limit' });
    expect(upstreamCalls).toHaveLength(0);
  });

  it('429 monthly_limit at the input-token limit; one below still passes', async () => {
    const token = await keys.sign(goodClaims());
    await usage.put('uid-123:2026-11', JSON.stringify({ input: 599999, output: 0, calls: 1 }));
    expect((await post(token)).status).toBe(200);
    expect((await post(token)).status).toBe(429);
  });

  it('a new month starts a fresh budget', async () => {
    await usage.put('uid-123:2026-10', JSON.stringify({ input: 0, output: 0, calls: 60 }));
    expect((await post(await keys.sign(goodClaims()))).status).toBe(200);
  });

  it('an unreadable usage record is logged and counted from zero again (documented fail-open; the spend limit is the ceiling)', async () => {
    await usage.put('uid-123:2026-11', '{oops');
    expect((await post(await keys.sign(goodClaims()))).status).toBe(200);
    expect(JSON.parse(usage.data.get('uid-123:2026-11')!)).toEqual({ input: 1000, output: 200, calls: 1 });
    expect(logs.join('\n')).toContain('usage_unreadable');
  });

  it('a successful reply without a usage block still counts one call', async () => {
    upstreamReply = () => new Response('{"content":[]}', { status: 200 });
    expect((await post(await keys.sign(goodClaims()))).status).toBe(200);
    expect(JSON.parse(usage.data.get('uid-123:2026-11')!)).toEqual({ input: 0, output: 0, calls: 1 });
    expect(logs.join('\n')).toContain('usage_missing');
  });

  it('503 auth_unavailable when Google keys cannot be fetched, nothing forwarded', async () => {
    const h = createHandler({
      getKey: async () => {
        throw new KeyFetchError('down');
      },
      fetchUpstream: async () => {
        throw new Error('must not be called');
      },
      now: () => now,
      log: (line) => logs.push(line),
    });
    const res = await h.fetch(
      new Request(URL_MSG, { method: 'POST', headers: { authorization: `Bearer ${await keys.sign(goodClaims())}` }, body: appBody }),
      env,
    );
    expect(res.status).toBe(503);
    expect(await res.json()).toEqual({ error: 'auth_unavailable' });
  });

  it('503 storage_unavailable when KV cannot be read, nothing forwarded', async () => {
    const broken = { get: async () => { throw new Error('kv down'); }, put: async () => {} };
    env.TESTERS = broken;
    expect((await post(await keys.sign(goodClaims()))).status).toBe(503);
    env.TESTERS = testers;
    env.USAGE = broken;
    expect((await post(await keys.sign(goodClaims()))).status).toBe(503);
    expect(upstreamCalls).toHaveLength(0);
  });

  it('a failed usage write still returns the paid reply, and logs it', async () => {
    env.USAGE = { get: async () => null, put: async () => { throw new Error('kv down'); } };
    const res = await post(await keys.sign(goodClaims()));
    expect(res.status).toBe(200);
    expect(logs.join('\n')).toContain('usage_put');
  });

  it('502 when the upstream body cannot be read', async () => {
    upstreamReply = () => ({ ok: true, status: 200, headers: new Headers(), text: async () => { throw new TypeError('reset'); } }) as unknown as Response;
    expect((await post(await keys.sign(goodClaims()))).status).toBe(502);
  });

  it('502 when upstream cannot be reached', async () => {
    upstreamReply = () => {
      throw new TypeError('network down');
    };
    const res = await post(await keys.sign(goodClaims()));
    expect(res.status).toBe(502);
  });

  it('never logs bodies, tokens, emails, the uid or the key, on any path', async () => {
    const token = await keys.sign(goodClaims());
    await post(token); // 200
    await post(null); // 401
    await post(await keys.sign(goodClaims({ email: 'stranger@example.com' }))); // 403
    await post(token, '{oops'); // 400
    await usage.put('uid-123:2026-11', JSON.stringify({ input: 0, output: 0, calls: 60 }));
    await post(token); // 429
    const all = logs.join('\n');
    expect(logs.length).toBeGreaterThan(0);
    for (const secret of [token, 'tester@example.com', 'Tester@Example.com', 'stranger@example.com', 'uid-123', 'sk-test-secret', '"messages"']) {
      expect(all).not.toContain(secret);
    }
    expect(all).toContain('"status":200');
  });
});

function only<T>(items: T[]): T {
  if (items.length !== 1) throw new Error(`expected 1 element, got ${items.length}`);
  return items[0];
}
