import { SignJWT, createLocalJWKSet, exportJWK, generateKeyPair, type JWK, type JWTVerifyGetKey } from 'jose';

export const PROJECT = 'autofit-test';

export interface TestKeys {
  sign: (claims: Record<string, unknown>, opts?: { kid?: string; exp?: number; iat?: number }) => Promise<string>;
  getKey: JWTVerifyGetKey;
  jwks: { keys: JWK[] };
}

/** A locally generated RSA key pair and a fake key fetcher: no network. */
export async function makeKeys(kid = 'k1'): Promise<TestKeys> {
  const { publicKey, privateKey } = await generateKeyPair('RS256', { extractable: true });
  const jwk = { ...(await exportJWK(publicKey)), kid, alg: 'RS256', use: 'sig' };
  const jwks = { keys: [jwk] };
  const now = Math.floor(Date.now() / 1000);
  return {
    jwks,
    getKey: createLocalJWKSet(jwks),
    sign: (claims, opts = {}) =>
      new SignJWT(claims)
        .setProtectedHeader({ alg: 'RS256', kid: opts.kid ?? kid })
        .setIssuedAt(opts.iat ?? now - 60)
        .setExpirationTime(opts.exp ?? now + 3600)
        .sign(privateKey),
  };
}

export const goodClaims = (extra: Record<string, unknown> = {}) => ({
  aud: PROJECT,
  iss: `https://securetoken.google.com/${PROJECT}`,
  sub: 'uid-123',
  email: 'Tester@Example.com',
  email_verified: true,
  ...extra,
});

/** In-memory stand-in for a KV namespace. */
export class FakeKv {
  readonly data = new Map<string, string>();
  async get(key: string): Promise<string | null> {
    return this.data.get(key) ?? null;
  }
  async put(key: string, value: string): Promise<void> {
    this.data.set(key, value);
  }
}
