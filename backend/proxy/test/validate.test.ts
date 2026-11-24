import { describe, expect, it } from 'vitest';
import {
  MAX_BODY_BYTES,
  addUsage,
  budgetExceeded,
  checkBody,
  monthKey,
  parseAllowedModels,
  parseLimit,
  parseMaxAge,
} from '../src/validate';

const models = ['claude-sonnet-5', 'claude-haiku-4-5-20251001'];
const body = (extra: Record<string, unknown> = {}) =>
  JSON.stringify({ model: 'claude-sonnet-5', max_tokens: 4000, messages: [{ role: 'user', content: 'hi' }], ...extra });

describe('checkBody', () => {
  it('accepts the requests the app sends', () => {
    expect(checkBody(body(), models)).toBe(true);
    expect(checkBody(body({ model: 'claude-haiku-4-5-20251001', max_tokens: 8192 }), models)).toBe(true);
  });
  it('rejects a model that is not allowed', () => {
    expect(checkBody(body({ model: 'claude-opus-5-5' }), models)).toBe(false);
    expect(checkBody(body({ model: undefined }), models)).toBe(false);
  });
  it('rejects max_tokens above 8192 or not a positive integer', () => {
    expect(checkBody(body({ max_tokens: 8193 }), models)).toBe(false);
    expect(checkBody(body({ max_tokens: 0 }), models)).toBe(false);
    expect(checkBody(body({ max_tokens: '100' }), models)).toBe(false);
    expect(checkBody(body({ max_tokens: 10.5 }), models)).toBe(false);
  });
  it('rejects streaming and tools', () => {
    expect(checkBody(body({ stream: true }), models)).toBe(false);
    expect(checkBody(body({ stream: false }), models)).toBe(true);
    expect(checkBody(body({ tools: [] }), models)).toBe(false);
  });
  it('rejects a body over 200 KB, malformed JSON and non-objects', () => {
    expect(checkBody(body({ system: 'x'.repeat(MAX_BODY_BYTES) }), models)).toBe(false);
    expect(checkBody('{not json', models)).toBe(false);
    expect(checkBody('[1,2]', models)).toBe(false);
    expect(checkBody('null', models)).toBe(false);
  });
  it('counts bytes, not characters', () => {
    // A 2-byte UTF-8 character: under the limit in characters, over it in bytes.
    expect(checkBody(body({ system: 'é'.repeat(MAX_BODY_BYTES / 2 + 10) }), models)).toBe(false);
  });
});

describe('budget', () => {
  const limits = { calls: 60, inputTokens: 600000 };
  it('allows a uid with no usage yet', () => {
    expect(budgetExceeded(null, limits)).toBe(false);
  });
  it('blocks at the call limit, not one below', () => {
    expect(budgetExceeded({ input: 0, output: 0, calls: 59 }, limits)).toBe(false);
    expect(budgetExceeded({ input: 0, output: 0, calls: 60 }, limits)).toBe(true);
  });
  it('blocks at the input-token limit, not one below', () => {
    expect(budgetExceeded({ input: 599999, output: 0, calls: 1 }, limits)).toBe(false);
    expect(budgetExceeded({ input: 600000, output: 0, calls: 1 }, limits)).toBe(true);
  });
  it('adds one call and the tokens', () => {
    expect(addUsage(null, 100, 20)).toEqual({ input: 100, output: 20, calls: 1 });
    expect(addUsage({ input: 100, output: 20, calls: 1 }, 50, 5)).toEqual({ input: 150, output: 25, calls: 2 });
  });
});

describe('monthKey (UTC)', () => {
  it('uses the UTC month', () => {
    expect(monthKey('uid1', new Date('2026-11-24T10:00:00Z'))).toBe('uid1:2026-11');
  });
  it('changes at UTC midnight on the 1st, not local midnight', () => {
    expect(monthKey('u', new Date('2026-11-30T23:59:59Z'))).toBe('u:2026-11');
    expect(monthKey('u', new Date('2026-12-01T00:00:00Z'))).toBe('u:2026-12');
    // 1 Dec 07:30 in Malaysia (UTC+8) is still November in UTC.
    expect(monthKey('u', new Date('2026-12-01T07:30:00+08:00'))).toBe('u:2026-11');
    expect(monthKey('u', new Date('2026-12-31T23:59:59Z'))).toBe('u:2026-12');
    expect(monthKey('u', new Date('2027-01-01T00:00:00Z'))).toBe('u:2027-01');
  });
});

describe('config parsing', () => {
  it('splits and trims allowed models', () => {
    expect(parseAllowedModels(' a , b,,')).toEqual(['a', 'b']);
    expect(parseAllowedModels(undefined)).toEqual([]);
  });
  it('falls back to the default limit when missing or invalid', () => {
    expect(parseLimit('10', 60)).toBe(10);
    expect(parseLimit(undefined, 60)).toBe(60);
    expect(parseLimit('abc', 60)).toBe(60);
    expect(parseLimit('-1', 60)).toBe(60);
  });
  it('reads max-age from Cache-Control', () => {
    expect(parseMaxAge('public, max-age=19369, must-revalidate, no-transform')).toBe(19369);
    expect(parseMaxAge('no-cache')).toBeNull();
    expect(parseMaxAge(null)).toBeNull();
  });
});
