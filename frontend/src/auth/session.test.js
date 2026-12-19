import { afterEach, describe, expect, it } from 'vitest';
import {
  REFRESH_WITHIN_MS,
  SESSION_KEY,
  decodeJwt,
  isExpired,
  needsRefresh,
  readSession,
  toSession,
  tokenExpiry,
  writeSession,
} from './session.js';

// base64url, as in a real JWT: no padding, '-' and '_' instead of '+' and '/'.
function base64url(text) {
  const bytes = new TextEncoder().encode(text);
  return btoa(String.fromCharCode(...bytes)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

const jwt = (payload) => `${base64url(JSON.stringify({ alg: 'HS256' }))}.${base64url(JSON.stringify(payload))}.sig`;
const NOW = Date.UTC(2026, 11, 17, 15, 0, 0);
const DAY = 24 * 60 * 60 * 1000;

afterEach(() => window.localStorage.clear());

describe('decodeJwt', () => {
  it('reads the payload of a token', () => {
    expect(decodeJwt(jwt({ sub: 'p@example.com', role: 'PLAYER', exp: 1_900_000_000 }))).toEqual({
      sub: 'p@example.com',
      role: 'PLAYER',
      exp: 1_900_000_000,
    });
  });

  it('reads UTF-8 text and base64url characters', () => {
    // "é" and "?>" give bytes whose base64 needs '-' or '_' in base64url.
    const payload = { sub: 'zoé@example.com', note: '??>>>' };
    expect(decodeJwt(jwt(payload))).toEqual(payload);
  });

  it('gives null for anything that is not a readable token', () => {
    expect(decodeJwt('token-123')).toBeNull();
    expect(decodeJwt('a.b.c')).toBeNull();
    expect(decodeJwt(`x.${base64url('"just a string"')}.y`)).toBeNull();
    expect(decodeJwt(null)).toBeNull();
  });
});

describe('expiry', () => {
  it('turns exp (seconds) into milliseconds', () => {
    expect(tokenExpiry(jwt({ exp: 1_900_000_000 }))).toBe(1_900_000_000_000);
    expect(tokenExpiry(jwt({ sub: 'no exp' }))).toBeNull();
    expect(tokenExpiry('not-a-jwt')).toBeNull();
  });

  it('says when a token has run out', () => {
    expect(isExpired(jwt({ exp: (NOW - 1000) / 1000 }), NOW)).toBe(true);
    expect(isExpired(jwt({ exp: (NOW + 60_000) / 1000 }), NOW)).toBe(false);
    // A token that says nothing is left to the backend to refuse.
    expect(isExpired('not-a-jwt', NOW)).toBe(false);
  });

  it('asks for a refresh within the last week only', () => {
    expect(REFRESH_WITHIN_MS).toBe(7 * DAY);
    expect(needsRefresh(jwt({ exp: (NOW + 6 * DAY) / 1000 }), NOW)).toBe(true);
    expect(needsRefresh(jwt({ exp: (NOW + 8 * DAY) / 1000 }), NOW)).toBe(false);
    expect(needsRefresh('not-a-jwt', NOW)).toBe(false);
  });
});

describe('toSession', () => {
  it('keeps the token, email, role and userId the backend sends', () => {
    expect(toSession({ token: 't', email: 'p@example.com', role: 'PLAYER', userId: 7, extra: 'dropped' })).toEqual({
      token: 't',
      email: 'p@example.com',
      role: 'PLAYER',
      userId: 7,
    });
  });

  it('keeps the userId already known when an older backend leaves it out', () => {
    expect(toSession({ token: 'n', email: 'p@example.com', role: 'PLAYER' }, { token: 'o', userId: 7 })).toEqual({
      token: 'n',
      email: 'p@example.com',
      role: 'PLAYER',
      userId: 7,
    });
    expect(toSession({ token: 'n', email: 'p@example.com', role: 'PLAYER' })).not.toHaveProperty('userId');
  });
});

describe('storage', () => {
  it('saves, reads and clears the session', () => {
    writeSession({ token: 't', email: 'p@example.com', role: 'PLAYER' });
    expect(readSession()).toEqual({ token: 't', email: 'p@example.com', role: 'PLAYER' });
    writeSession(null);
    expect(window.localStorage.getItem(SESSION_KEY)).toBeNull();
    expect(readSession()).toBeNull();
  });

  it('treats bad data as signed out', () => {
    window.localStorage.setItem(SESSION_KEY, '{"email":"no token"}');
    expect(readSession()).toBeNull();
    window.localStorage.setItem(SESSION_KEY, 'not json');
    expect(readSession()).toBeNull();
  });
});
