// Pure checks for the proxy (api-proxy spec §1). No I/O here, so every rule is unit-tested without a network.

/** Largest request body the proxy forwards. The app's routine request is far smaller. */
export const MAX_BODY_BYTES = 200 * 1024;
/** Equal to AutoFitConstants.AI_MAX_TOKENS_ROUTINE (the app's largest request); raise both together. */
export const MAX_TOKENS_LIMIT = 8192;

export interface Usage {
  input: number;
  output: number;
  calls: number;
}

export interface Limits {
  calls: number;
  inputTokens: number;
}

/**
 * True when the body looks like one of the app's two requests: allowed model, bounded max_tokens, no streaming,
 * no tools, at most 200 KB. Anything else is refused before it reaches Anthropic.
 */
export function checkBody(raw: string, allowedModels: string[]): boolean {
  if (new TextEncoder().encode(raw).length > MAX_BODY_BYTES) return false;
  let body: unknown;
  try {
    body = JSON.parse(raw);
  } catch {
    return false;
  }
  if (typeof body !== 'object' || body === null || Array.isArray(body)) return false;
  const b = body as Record<string, unknown>;
  if (typeof b.model !== 'string' || !allowedModels.includes(b.model)) return false;
  const maxTokens = b.max_tokens;
  if (typeof maxTokens !== 'number' || !Number.isInteger(maxTokens) || maxTokens < 1 || maxTokens > MAX_TOKENS_LIMIT) return false;
  if (b.stream === true) return false;
  if ('tools' in b) return false;
  return true;
}

/** KV key for one user's monthly budget. UTC, so the month changes at the same moment for every tester. */
export function monthKey(uid: string, now: Date): string {
  const month = String(now.getUTCMonth() + 1).padStart(2, '0');
  return `${uid}:${now.getUTCFullYear()}-${month}`;
}

export function budgetExceeded(usage: Usage | null, limits: Limits): boolean {
  if (usage === null) return false;
  return usage.calls >= limits.calls || usage.input >= limits.inputTokens;
}

export function addUsage(usage: Usage | null, inputTokens: number, outputTokens: number): Usage {
  return {
    input: (usage?.input ?? 0) + inputTokens,
    output: (usage?.output ?? 0) + outputTokens,
    calls: (usage?.calls ?? 0) + 1,
  };
}

/** Reads a stored usage record; anything unreadable counts as no usage rather than blocking the tester. */
export function parseUsage(raw: string | null): Usage | null {
  if (raw === null) return null;
  try {
    const u = JSON.parse(raw) as Partial<Usage>;
    return { input: Number(u.input) || 0, output: Number(u.output) || 0, calls: Number(u.calls) || 0 };
  } catch {
    return null;
  }
}

export function parseAllowedModels(value: string | undefined): string[] {
  return (value ?? '')
    .split(',')
    .map((m) => m.trim())
    .filter((m) => m.length > 0);
}

export function parseLimit(value: string | undefined, fallback: number): number {
  const n = Number(value);
  return Number.isInteger(n) && n > 0 ? n : fallback;
}

/** `max-age` seconds from a Cache-Control header, or null. */
export function parseMaxAge(cacheControl: string | null): number | null {
  const match = /max-age=(\d+)/i.exec(cacheControl ?? '');
  return match ? Number(match[1]) : null;
}
