import { useCallback, useEffect, useRef, useState } from 'react';
import { listLeagues } from '../services/leagueService.js';

const STORAGE_KEY = 'alphaDraft.leagueId';

function readStoredId() {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    return raw == null ? null : Number(raw);
  } catch {
    return null;
  }
}

function storeId(id) {
  try {
    if (id == null) window.localStorage.removeItem(STORAGE_KEY);
    else window.localStorage.setItem(STORAGE_KEY, String(id));
  } catch {
    // Storage unavailable: the choice lasts until reload.
  }
}

// The league the remembered choice points at if it still exists, otherwise one you play in,
// otherwise the first league.
export function pickLeague(leagues, wanted) {
  if (leagues.some((l) => l.id === wanted)) return wanted;
  const mine = leagues.find((l) => l.myStatus === 'ACCEPTED');
  return mine ? mine.id : leagues[0]?.id ?? null;
}

// Every league and the one the player is looking at. The choice is remembered between visits.
function useLeagues(token, onUnauthorized) {
  const [leagues, setLeagues] = useState([]);
  const [leagueId, setLeagueId] = useState(readStoredId);
  const [isLoading, setIsLoading] = useState(true);
  const wantedRef = useRef(leagueId);

  const onUnauthorizedRef = useRef(onUnauthorized);
  useEffect(() => {
    onUnauthorizedRef.current = onUnauthorized;
  });

  // preferId: a league to switch to once the list is loaded (for example one just created).
  const reload = useCallback(
    async (preferId) => {
      if (!token) return;
      try {
        const next = (await listLeagues(token)) ?? [];
        setLeagues(next);
        const chosen = pickLeague(next, preferId ?? wantedRef.current);
        wantedRef.current = chosen;
        setLeagueId(chosen);
        storeId(chosen);
      } catch (err) {
        if (err?.status === 401) onUnauthorizedRef.current?.();
      } finally {
        setIsLoading(false);
      }
    },
    [token],
  );

  useEffect(() => {
    reload();
  }, [reload]);

  const chooseLeague = useCallback((id) => {
    wantedRef.current = id;
    setLeagueId(id);
    storeId(id);
  }, []);

  return { leagues, leagueId, isLoading, chooseLeague, reload };
}

export default useLeagues;
