import { useEffect, useSyncExternalStore } from 'react';
import { useLocation } from 'react-router';
import { useAuth } from '../auth/useAuth.js';
import { getPendingTradeCount } from '../services/tradeService.js';

// How many offers wait for your answer in one league. The tabs and the phone menu share this one
// number, so moving between pages asks the server at most every half minute.
const FRESH_MS = 30000;
const NONE = { key: null, count: 0, at: 0 };
let state = NONE;
let inFlight = null;
const listeners = new Set();

function subscribe(listener) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

function set(next) {
  state = next;
  listeners.forEach((listener) => listener());
}

async function refresh(leagueId, token, force = false) {
  const key = `${leagueId}:${token}`;
  if (inFlight === key && !force) return;
  if (!force && state.key === key && Date.now() - state.at < FRESH_MS) return;
  inFlight = key;
  try {
    const { incoming } = (await getPendingTradeCount(leagueId, token)) ?? {};
    if (inFlight === key) set({ key, count: incoming ?? 0, at: Date.now() });
  } catch {
    // Only a badge: leave it as it was and ask again later.
    if (inFlight === key) set({ key, count: state.key === key ? state.count : 0, at: Date.now() });
  } finally {
    if (inFlight === key) inFlight = null;
  }
}

// Call after answering an offer, so the badge drops at once.
export function refreshPendingTrades(leagueId, token) {
  return refresh(leagueId, token, true);
}

export default function usePendingTrades(leagueId) {
  const { token } = useAuth();
  const { pathname } = useLocation();
  const current = useSyncExternalStore(subscribe, () => state);

  useEffect(() => {
    if (leagueId != null && token) refresh(leagueId, token);
  }, [leagueId, token, pathname]);

  return leagueId != null && current.key === `${leagueId}:${token}` ? current.count : 0;
}
