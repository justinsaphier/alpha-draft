// The saved session and what its token says about itself. Plain functions, so they are easy to test.

export const SESSION_KEY = 'alphaDraft.session';

// A token that runs out within this window is swapped for a fresh one (see AuthProvider).
export const REFRESH_WITHIN_MS = 7 * 24 * 60 * 60 * 1000;

// The payload of a JWT, decoded from base64url. There is no signature check: only the backend can
// verify a token, the app only wants to know when it runs out. Null for anything unreadable.
export function decodeJwt(token) {
  const part = typeof token === 'string' ? token.split('.')[1] : null;
  if (!part) return null;
  try {
    const base64 = part.replace(/-/g, '+').replace(/_/g, '/');
    const binary = atob(base64.padEnd(Math.ceil(base64.length / 4) * 4, '='));
    // atob gives one character per byte; this turns the UTF-8 bytes back into text.
    const text = decodeURIComponent(
      Array.from(binary, (ch) => `%${ch.charCodeAt(0).toString(16).padStart(2, '0')}`).join(''),
    );
    const payload = JSON.parse(text);
    return payload && typeof payload === 'object' ? payload : null;
  } catch {
    return null;
  }
}

// When the token stops working, in ms since 1970. Null when the token does not say, and then the
// app leaves it to the backend to refuse it.
export function tokenExpiry(token) {
  const exp = decodeJwt(token)?.exp;
  return typeof exp === 'number' && Number.isFinite(exp) ? exp * 1000 : null;
}

export function isExpired(token, now = Date.now()) {
  const expiry = tokenExpiry(token);
  return expiry != null && expiry <= now;
}

export function needsRefresh(token, now = Date.now()) {
  const expiry = tokenExpiry(token);
  return expiry != null && expiry - now < REFRESH_WITHIN_MS;
}

// The session to keep from a sign-in, sign-up or refresh answer. An older backend sends no userId,
// so the one already known is kept.
export function toSession(result, previous = null) {
  const session = { token: result.token, email: result.email, role: result.role };
  const userId = result.userId ?? previous?.userId;
  return userId == null ? session : { ...session, userId };
}

// Storage can be unavailable or hold bad data, so any failure means "signed out".
export function readSession() {
  try {
    const raw = window.localStorage.getItem(SESSION_KEY);
    const session = raw ? JSON.parse(raw) : null;
    return session && typeof session.token === 'string' ? session : null;
  } catch {
    return null;
  }
}

export function writeSession(session) {
  try {
    if (session) {
      window.localStorage.setItem(SESSION_KEY, JSON.stringify(session));
    } else {
      window.localStorage.removeItem(SESSION_KEY);
    }
  } catch {
    // Storage is unavailable (e.g. private mode); the session still works until reload.
  }
}
