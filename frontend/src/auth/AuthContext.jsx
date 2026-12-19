import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import * as accountService from '../services/accountService.js';
import { setUnauthorizedHandler } from '../services/api.js';
import * as stockService from '../services/stockService.js';
import { AuthContext } from './context.js';
import { SESSION_KEY, isExpired, needsRefresh, readSession, toSession, writeSession } from './session.js';

// Focus and visibility events often fire together; one refresh check per this long is enough.
const CHECK_COOLDOWN_MS = 30_000;

// The saved session, unless its token has already run out (then the player sees "session expired").
function initialState() {
  const session = readSession();
  if (session && isExpired(session.token)) {
    return { session: null, endedBy: 'expired' };
  }
  return { session, endedBy: null };
}

// Holds the signed-in user, their role and token. Components read it with useAuth().
// The token is swapped for a fresh one when it is close to running out, checked on load and each
// time the window regains focus. A 401 from any request ends the session as "expired".
export function AuthProvider({ children }) {
  const [state, setState] = useState(initialState);
  const { session, endedBy } = state;

  // Storage follows the state, so every way a session starts or ends is saved the same way.
  useEffect(() => {
    writeSession(session);
  }, [session]);

  // Signing in or out in another tab does the same here.
  useEffect(() => {
    function onStorage(event) {
      if (event.key !== SESSION_KEY && event.key !== null) return;
      const stored = readSession();
      setState((current) => {
        if (stored?.token === current.session?.token) return current;
        return stored ? { session: stored, endedBy: null } : { session: null, endedBy: 'manual' };
      });
    }
    window.addEventListener('storage', onStorage);
    return () => window.removeEventListener('storage', onStorage);
  }, []);

  // token: the token a request was refused with. A late answer for an older session is ignored.
  const expireSession = useCallback((token) => {
    setState((current) => {
      if (!current.session || (token && current.session.token !== token)) return current;
      return { session: null, endedBy: 'expired' };
    });
  }, []);

  useEffect(() => setUnauthorizedHandler(expireSession), [expireSession]);

  const sessionRef = useRef(session);
  useEffect(() => {
    sessionRef.current = session;
  }, [session]);
  const refresh = useRef({ running: false, unsupported: false, lastCheck: 0 });

  // Signs out a token that has run out, and swaps one that runs out within a week for a fresh one.
  const checkSession = useCallback(async () => {
    const current = sessionRef.current;
    const status = refresh.current;
    if (!current) return;
    if (isExpired(current.token)) {
      expireSession(current.token);
      return;
    }
    if (status.running || status.unsupported || !needsRefresh(current.token)) return;
    if (Date.now() - status.lastCheck < CHECK_COOLDOWN_MS) return;
    status.running = true;
    status.lastCheck = Date.now();
    try {
      const result = await accountService.refreshSession(current.token);
      if (result?.token) {
        setState((latest) =>
          latest.session?.token === current.token ? { session: toSession(result, latest.session), endedBy: null } : latest,
        );
      }
    } catch (err) {
      if (err?.status === 404) {
        // An older backend without /auth/refresh: keep the token until it runs out.
        status.unsupported = true;
      } else if (err?.status === 401) {
        expireSession(current.token);
      }
      // Anything else (offline, server asleep): try again the next time the window gets focus.
    } finally {
      status.running = false;
    }
  }, [expireSession]);

  useEffect(() => {
    const check = () => {
      checkSession();
    };
    const onVisible = () => {
      if (document.visibilityState === 'visible') check();
    };
    check();
    window.addEventListener('focus', check);
    document.addEventListener('visibilitychange', onVisible);
    return () => {
      window.removeEventListener('focus', check);
      document.removeEventListener('visibilitychange', onVisible);
    };
  }, [checkSession]);

  const startSession = useCallback((result) => {
    const next = toSession(result);
    setState({ session: next, endedBy: null });
    return next;
  }, []);

  const signIn = useCallback(
    async (credentials) => startSession(await stockService.signIn(credentials)),
    [startSession],
  );

  const signUp = useCallback(
    async (credentials) => startSession(await stockService.signUp(credentials)),
    [startSession],
  );

  // Keeps a fresh token the backend sent for this player outside sign-in (a password change signs
  // out every older session, then sends this one a new token). No answer at all, as from an older
  // backend that replies 204, keeps the current session. Returns the session now in use.
  const updateSession = useCallback((result) => {
    if (!result?.token) return sessionRef.current;
    const next = toSession(result, sessionRef.current);
    sessionRef.current = next;
    setState({ session: next, endedBy: null });
    return next;
  }, []);

  const signOut = useCallback(() => {
    setState({ session: null, endedBy: 'manual' });
  }, []);

  const value = useMemo(
    () => ({
      isSignedIn: session !== null,
      user: session ? { email: session.email, role: session.role, userId: session.userId ?? null } : null,
      token: session ? session.token : null,
      // Null when the backend is too old to send it.
      userId: session?.userId ?? null,
      // Only for showing or hiding admin controls. The backend checks the role on every request.
      isAdmin: session !== null && session.role === 'ADMIN',
      // Why the last session ended: 'expired' (the token stopped working) or 'manual' (signed out).
      endedBy: session ? null : endedBy,
      sessionExpired: session === null && endedBy === 'expired',
      signIn,
      signUp,
      signOut,
      updateSession,
      expireSession,
    }),
    [session, endedBy, signIn, signUp, signOut, updateSession, expireSession],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
