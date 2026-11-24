// Firebase ID token verification (api-proxy spec §1). The key getter is injectable so tests use a local key pair.
import { createLocalJWKSet, jwtVerify, type JSONWebKeySet, type JWTVerifyGetKey } from 'jose';
import { parseMaxAge } from './validate';

export const GOOGLE_JWKS_URL = 'https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com';
/** Used only when Google sends no max-age. */
const DEFAULT_KEY_CACHE_SECONDS = 3600;

/** Google's keys could not be fetched: the proxy answers 503 (not 401), so the app does not tell the user to sign in again. */
export class KeyFetchError extends Error {}

export interface VerifiedUser {
  uid: string;
  /** Lower-case, matching the TESTERS keys. */
  email: string;
}

/**
 * Google's public keys, cached for as long as Google's Cache-Control says. A failed fetch throws, so verification
 * fails closed (the caller answers 503 auth_unavailable), never open.
 */
export function cachedRemoteKeys(
  url: string,
  fetchFn: (url: string) => Promise<Response> = (u) => fetch(u),
  nowMs: () => number = Date.now,
): JWTVerifyGetKey {
  let cache: { getKey: JWTVerifyGetKey; expiresAt: number } | null = null;
  return async (header, token) => {
    if (cache === null || nowMs() >= cache.expiresAt) {
      let res: Response;
      let jwks: JSONWebKeySet;
      try {
        res = await fetchFn(url);
        if (!res.ok) throw new Error(`status ${res.status}`);
        jwks = (await res.json()) as JSONWebKeySet;
      } catch (e) {
        throw new KeyFetchError(`key fetch failed: ${e instanceof Error ? e.message : 'unknown'}`);
      }
      const maxAge = parseMaxAge(res.headers.get('cache-control')) ?? DEFAULT_KEY_CACHE_SECONDS;
      cache = { getKey: createLocalJWKSet(jwks), expiresAt: nowMs() + maxAge * 1000 };
    }
    return cache.getKey(header, token);
  };
}

/**
 * The user behind a Firebase ID token, or null for ANY problem with the token: bad signature, not RS256, wrong aud or iss,
 * expired, empty sub, missing email or an unverified email. The caller answers null with 401 token_invalid. Throws
 * [KeyFetchError] when Google's keys are unavailable (still no access: the caller answers 503).
 */
export async function verifyFirebaseToken(
  token: string,
  projectId: string,
  getKey: JWTVerifyGetKey,
): Promise<VerifiedUser | null> {
  try {
    const { payload } = await jwtVerify(token, getKey, {
      algorithms: ['RS256'],
      audience: projectId,
      issuer: `https://securetoken.google.com/${projectId}`,
      requiredClaims: ['exp', 'iat', 'sub'],
    });
    const { sub, email, email_verified: emailVerified } = payload as Record<string, unknown>;
    if (typeof sub !== 'string' || sub.length === 0) return null;
    if (typeof email !== 'string' || email.length === 0) return null;
    if (emailVerified !== true) return null;
    return { uid: sub, email: email.toLowerCase() };
  } catch (e) {
    if (e instanceof KeyFetchError) throw e;
    return null;
  }
}
