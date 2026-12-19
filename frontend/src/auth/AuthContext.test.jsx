import { act, fireEvent, render, renderHook, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import * as accountService from '../services/accountService.js';
import { call } from '../services/api.js';
import * as stockService from '../services/stockService.js';
import { AuthProvider } from './AuthContext.jsx';
import { SESSION_KEY } from './session.js';
import { useAuth } from './useAuth.js';

vi.mock('../services/stockService.js', () => ({
  signIn: vi.fn(),
  signUp: vi.fn(),
}));

vi.mock('../services/accountService.js', () => ({
  refreshSession: vi.fn(),
}));

const wrapper = ({ children }) => <AuthProvider>{children}</AuthProvider>;
const SESSION = { token: 'token-123', email: 'p@example.com', role: 'PLAYER' };
const DAY = 24 * 60 * 60 * 1000;

// A JWT whose payload says it runs out `ms` from now. Only the payload matters to the app.
function tokenExpiringIn(ms, subject = 'p@example.com') {
  const encode = (value) => btoa(JSON.stringify(value)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `${encode({ alg: 'HS256' })}.${encode({ sub: subject, exp: Math.floor((Date.now() + ms) / 1000) })}.signature`;
}

const stored = () => JSON.parse(window.localStorage.getItem(SESSION_KEY));
const save = (session) => window.localStorage.setItem(SESSION_KEY, JSON.stringify(session));

describe('AuthContext', () => {
  beforeEach(() => {
    window.localStorage.clear();
    vi.clearAllMocks();
  });

  afterEach(() => {
    window.localStorage.clear();
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  it('starts signed out when nothing is stored', () => {
    const { result } = renderHook(() => useAuth(), { wrapper });

    expect(result.current.isSignedIn).toBe(false);
    expect(result.current.user).toBeNull();
    expect(result.current.token).toBeNull();
    expect(result.current.sessionExpired).toBe(false);
  });

  it('signIn stores the token and exposes the user and role', async () => {
    stockService.signIn.mockResolvedValue(SESSION);
    const { result } = renderHook(() => useAuth(), { wrapper });

    await act(() => result.current.signIn({ email: 'p@example.com', password: 'correct horse' }));

    expect(stockService.signIn).toHaveBeenCalledWith({ email: 'p@example.com', password: 'correct horse' });
    expect(result.current.isSignedIn).toBe(true);
    // An older backend sends no userId.
    expect(result.current.user).toEqual({ email: 'p@example.com', role: 'PLAYER', userId: null });
    expect(result.current.token).toBe('token-123');
    expect(stored()).toEqual(SESSION);
  });

  it('keeps the userId the backend sends', async () => {
    stockService.signIn.mockResolvedValue({ ...SESSION, userId: 7 });
    const { result } = renderHook(() => useAuth(), { wrapper });

    await act(() => result.current.signIn({ email: 'p@example.com', password: 'correct horse' }));

    expect(result.current.userId).toBe(7);
    expect(result.current.user.userId).toBe(7);
    expect(stored().userId).toBe(7);
  });

  it('signUp stores the new session the same way', async () => {
    stockService.signUp.mockResolvedValue(SESSION);
    const { result } = renderHook(() => useAuth(), { wrapper });

    await act(() => result.current.signUp({ email: 'p@example.com', password: 'correct horse' }));

    expect(result.current.isSignedIn).toBe(true);
    expect(result.current.token).toBe('token-123');
  });

  it('a failed sign-in leaves the user signed out and rethrows the error', async () => {
    stockService.signIn.mockRejectedValue(new Error('Email or password is incorrect.'));
    const { result } = renderHook(() => useAuth(), { wrapper });

    await expect(
      act(() => result.current.signIn({ email: 'p@example.com', password: 'wrong' })),
    ).rejects.toThrow('Email or password is incorrect.');
    expect(result.current.isSignedIn).toBe(false);
    expect(window.localStorage.getItem(SESSION_KEY)).toBeNull();
  });

  it('signOut clears the user and the stored session, and is not an expiry', async () => {
    stockService.signIn.mockResolvedValue(SESSION);
    const { result } = renderHook(() => useAuth(), { wrapper });
    await act(() => result.current.signIn({ email: 'p@example.com', password: 'correct horse' }));

    act(() => result.current.signOut());

    expect(result.current.isSignedIn).toBe(false);
    expect(result.current.endedBy).toBe('manual');
    expect(result.current.sessionExpired).toBe(false);
    expect(window.localStorage.getItem(SESSION_KEY)).toBeNull();
  });

  it('restores a saved session when the provider mounts', () => {
    save(SESSION);

    const { result } = renderHook(() => useAuth(), { wrapper });

    expect(result.current.isSignedIn).toBe(true);
    expect(result.current.user.role).toBe('PLAYER');
  });

  it('ignores corrupt saved data and starts signed out', () => {
    window.localStorage.setItem(SESSION_KEY, '{not json');

    const { result } = renderHook(() => useAuth(), { wrapper });

    expect(result.current.isSignedIn).toBe(false);
  });

  it('useAuth throws when used outside AuthProvider', () => {
    const consoleError = vi.spyOn(console, 'error').mockImplementation(() => {});

    expect(() => renderHook(() => useAuth())).toThrow('useAuth must be used inside an AuthProvider');

    consoleError.mockRestore();
  });

  it('updates the rendered UI after sign-in', async () => {
    stockService.signIn.mockResolvedValue(SESSION);
    function Probe() {
      const auth = useAuth();
      return (
        <>
          <p>{auth.isSignedIn ? 'in' : 'out'}</p>
          <button type="button" onClick={() => auth.signIn({ email: 'p@example.com', password: 'correct horse' })}>
            Sign in
          </button>
        </>
      );
    }
    render(
      <AuthProvider>
        <Probe />
      </AuthProvider>,
    );

    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }));

    await waitFor(() => expect(screen.getByText('in')).toBeInTheDocument());
  });

  describe('updateSession', () => {
    it('keeps the fresh token a password change sends back', () => {
      save({ ...SESSION, userId: 7 });
      const { result } = renderHook(() => useAuth(), { wrapper });

      act(() => {
        result.current.updateSession({ token: 'fresh', email: 'p@example.com', role: 'PLAYER' });
      });

      expect(result.current.token).toBe('fresh');
      // The answer had no userId, so the one already known stays.
      expect(stored()).toEqual({ token: 'fresh', email: 'p@example.com', role: 'PLAYER', userId: 7 });
    });

    it('keeps the current session when there is no answer (an older backend sends 204)', () => {
      save(SESSION);
      const { result } = renderHook(() => useAuth(), { wrapper });

      act(() => {
        result.current.updateSession(null);
      });

      expect(result.current.token).toBe('token-123');
      expect(stored()).toEqual(SESSION);
    });
  });

  describe('session expiry and refresh', () => {
    it('treats a saved token that has run out as an expired session', () => {
      save({ ...SESSION, token: tokenExpiringIn(-60_000) });

      const { result } = renderHook(() => useAuth(), { wrapper });

      expect(result.current.isSignedIn).toBe(false);
      expect(result.current.sessionExpired).toBe(true);
      expect(window.localStorage.getItem(SESSION_KEY)).toBeNull();
      expect(accountService.refreshSession).not.toHaveBeenCalled();
    });

    it('swaps a token that runs out within a week for a fresh one when the app loads', async () => {
      const old = tokenExpiringIn(2 * DAY);
      const fresh = tokenExpiringIn(30 * DAY);
      save({ ...SESSION, token: old });
      accountService.refreshSession.mockResolvedValue({ token: fresh, email: 'p@example.com', role: 'PLAYER', userId: 7 });

      const { result } = renderHook(() => useAuth(), { wrapper });

      await waitFor(() => expect(result.current.token).toBe(fresh));
      expect(accountService.refreshSession).toHaveBeenCalledWith(old);
      expect(result.current.userId).toBe(7);
      expect(stored()).toEqual({ token: fresh, email: 'p@example.com', role: 'PLAYER', userId: 7 });
    });

    it('leaves a token with more than a week to run alone', () => {
      save({ ...SESSION, token: tokenExpiringIn(20 * DAY) });

      renderHook(() => useAuth(), { wrapper });

      expect(accountService.refreshSession).not.toHaveBeenCalled();
    });

    it('checks again when the window regains focus', async () => {
      vi.useFakeTimers({ toFake: ['Date'] });
      const token = tokenExpiringIn(8 * DAY);
      save({ ...SESSION, token });
      accountService.refreshSession.mockResolvedValue({ token: 'fresh', email: 'p@example.com', role: 'PLAYER' });
      const { result } = renderHook(() => useAuth(), { wrapper });
      expect(accountService.refreshSession).not.toHaveBeenCalled();

      // Two days later the token has under a week left.
      vi.setSystemTime(Date.now() + 2 * DAY);
      act(() => {
        window.dispatchEvent(new Event('focus'));
      });

      await waitFor(() => expect(result.current.token).toBe('fresh'));
      expect(accountService.refreshSession).toHaveBeenCalledWith(token);
    });

    it('ignores a 404 from an older backend and does not ask again', async () => {
      vi.useFakeTimers({ toFake: ['Date'] });
      const token = tokenExpiringIn(2 * DAY);
      save({ ...SESSION, token });
      accountService.refreshSession.mockRejectedValue(Object.assign(new Error('Not found'), { status: 404 }));
      const { result } = renderHook(() => useAuth(), { wrapper });
      await waitFor(() => expect(accountService.refreshSession).toHaveBeenCalledTimes(1));

      vi.setSystemTime(Date.now() + 60_000);
      act(() => {
        window.dispatchEvent(new Event('focus'));
      });

      expect(result.current.isSignedIn).toBe(true);
      expect(result.current.token).toBe(token);
      expect(accountService.refreshSession).toHaveBeenCalledTimes(1);
    });

    it('ends the session as expired when the refresh is refused (401)', async () => {
      save({ ...SESSION, token: tokenExpiringIn(2 * DAY) });
      accountService.refreshSession.mockRejectedValue(Object.assign(new Error('Unauthorized'), { status: 401 }));

      const { result } = renderHook(() => useAuth(), { wrapper });

      await waitFor(() => expect(result.current.isSignedIn).toBe(false));
      expect(result.current.sessionExpired).toBe(true);
    });

    it('keeps the session through a refresh that fails for another reason (server asleep)', async () => {
      const token = tokenExpiringIn(2 * DAY);
      save({ ...SESSION, token });
      accountService.refreshSession.mockRejectedValue(Object.assign(new Error('Unreachable'), { status: 0 }));

      const { result } = renderHook(() => useAuth(), { wrapper });

      await waitFor(() => expect(accountService.refreshSession).toHaveBeenCalled());
      expect(result.current.isSignedIn).toBe(true);
      expect(result.current.token).toBe(token);
    });
  });

  describe('a 401 from any request', () => {
    function answer401() {
      return vi.spyOn(globalThis, 'fetch').mockImplementation(
        async () => new Response(JSON.stringify({ message: 'Unauthorized' }), { status: 401 }),
      );
    }

    it('ends the session as expired', async () => {
      save(SESSION);
      answer401();
      const { result } = renderHook(() => useAuth(), { wrapper });

      await act(() => expect(call('/leagues', { token: 'token-123' })).rejects.toMatchObject({ status: 401 }));

      expect(result.current.isSignedIn).toBe(false);
      expect(result.current.sessionExpired).toBe(true);
    });

    it('ignores a late 401 for an older token', async () => {
      save(SESSION);
      answer401();
      const { result } = renderHook(() => useAuth(), { wrapper });

      await act(() => expect(call('/leagues', { token: 'an-older-token' })).rejects.toMatchObject({ status: 401 }));

      expect(result.current.isSignedIn).toBe(true);
    });

    it('ignores a 401 for a request sent without a token (a wrong password)', async () => {
      save(SESSION);
      answer401();
      const { result } = renderHook(() => useAuth(), { wrapper });

      await act(() => expect(call('/auth/signin', { method: 'POST', body: {} })).rejects.toMatchObject({ status: 401 }));

      expect(result.current.isSignedIn).toBe(true);
    });
  });
});
