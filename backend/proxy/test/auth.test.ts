import { describe, expect, it } from 'vitest';
import { SignJWT } from 'jose';
import { KeyFetchError, cachedRemoteKeys, verifyFirebaseToken } from '../src/auth';
import { PROJECT, goodClaims, makeKeys } from './helpers';

describe('verifyFirebaseToken', () => {
  it('accepts a valid token and lower-cases the email', async () => {
    const k = await makeKeys();
    const user = await verifyFirebaseToken(await k.sign(goodClaims()), PROJECT, k.getKey);
    expect(user).toEqual({ uid: 'uid-123', email: 'tester@example.com' });
  });
  it('rejects the wrong audience', async () => {
    const k = await makeKeys();
    expect(await verifyFirebaseToken(await k.sign(goodClaims({ aud: 'other-project' })), PROJECT, k.getKey)).toBeNull();
  });
  it('rejects the wrong issuer', async () => {
    const k = await makeKeys();
    const t = await k.sign(goodClaims({ iss: 'https://securetoken.google.com/other-project' }));
    expect(await verifyFirebaseToken(t, PROJECT, k.getKey)).toBeNull();
  });
  it('rejects an expired token', async () => {
    const k = await makeKeys();
    const now = Math.floor(Date.now() / 1000);
    const t = await k.sign(goodClaims(), { iat: now - 7200, exp: now - 3600 });
    expect(await verifyFirebaseToken(t, PROJECT, k.getKey)).toBeNull();
  });
  it('rejects an unverified or non-boolean email_verified', async () => {
    const k = await makeKeys();
    expect(await verifyFirebaseToken(await k.sign(goodClaims({ email_verified: false })), PROJECT, k.getKey)).toBeNull();
    expect(await verifyFirebaseToken(await k.sign(goodClaims({ email_verified: 'true' })), PROJECT, k.getKey)).toBeNull();
  });
  it('rejects an empty sub or a missing email', async () => {
    const k = await makeKeys();
    expect(await verifyFirebaseToken(await k.sign(goodClaims({ sub: '' })), PROJECT, k.getKey)).toBeNull();
    expect(await verifyFirebaseToken(await k.sign(goodClaims({ email: undefined })), PROJECT, k.getKey)).toBeNull();
  });
  it('rejects a token signed by another key with the same kid (bad signature)', async () => {
    const trusted = await makeKeys('k1');
    const attacker = await makeKeys('k1');
    expect(await verifyFirebaseToken(await attacker.sign(goodClaims()), PROJECT, trusted.getKey)).toBeNull();
  });
  it('rejects an HS256 token signed with the public key bytes (algorithm confusion)', async () => {
    const k = await makeKeys();
    const secret = new TextEncoder().encode(JSON.stringify(k.jwks.keys[0]));
    const forged = await new SignJWT(goodClaims())
      .setProtectedHeader({ alg: 'HS256', kid: 'k1' })
      .setIssuedAt()
      .setExpirationTime('1h')
      .sign(secret);
    expect(await verifyFirebaseToken(forged, PROJECT, k.getKey)).toBeNull();
  });
  it('rejects garbage and an unsigned (alg none) token', async () => {
    const k = await makeKeys();
    expect(await verifyFirebaseToken('not.a.jwt', PROJECT, k.getKey)).toBeNull();
    const unsigned = 'eyJhbGciOiJub25lIn0.' + btoa(JSON.stringify(goodClaims())).replace(/=+$/, '') + '.';
    expect(await verifyFirebaseToken(unsigned, PROJECT, k.getKey)).toBeNull();
  });
});

describe('cachedRemoteKeys', () => {
  it('fetches once, then serves from cache until max-age passes', async () => {
    const k = await makeKeys();
    let fetches = 0;
    let clock = 1_000_000;
    const fakeFetch = async () => {
      fetches++;
      return new Response(JSON.stringify(k.jwks), { headers: { 'cache-control': 'public, max-age=100' } });
    };
    const getKey = cachedRemoteKeys('https://example.test/jwks', fakeFetch, () => clock);
    const token = await k.sign(goodClaims());
    expect(await verifyFirebaseToken(token, PROJECT, getKey)).not.toBeNull();
    expect(await verifyFirebaseToken(token, PROJECT, getKey)).not.toBeNull();
    expect(fetches).toBe(1);
    clock += 101_000;
    expect(await verifyFirebaseToken(token, PROJECT, getKey)).not.toBeNull();
    expect(fetches).toBe(2);
  });
  it('fails closed when the key endpoint is down: KeyFetchError, never a user', async () => {
    const k = await makeKeys();
    const getKey = cachedRemoteKeys('https://example.test/jwks', async () => new Response('down', { status: 503 }), () => 0);
    await expect(verifyFirebaseToken(await k.sign(goodClaims()), PROJECT, getKey)).rejects.toBeInstanceOf(KeyFetchError);
    const throwing = cachedRemoteKeys('https://example.test/jwks', async () => { throw new TypeError('dns'); }, () => 0);
    await expect(verifyFirebaseToken(await k.sign(goodClaims()), PROJECT, throwing)).rejects.toBeInstanceOf(KeyFetchError);
  });
});
