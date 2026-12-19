import { useCallback, useEffect, useMemo, useState } from 'react';
import { listLeagues } from '../services/leagueService.js';

// The league the remembered choice points at if it still exists, otherwise one you play in,
// otherwise the first league.
export function pickLeague(leagues, wanted) {
  if (leagues.some((l) => l.id === wanted)) return wanted;
  const mine = leagues.find((l) => l.myStatus === 'ACCEPTED');
  return mine ? mine.id : leagues[0]?.id ?? null;
}

// Every league, with where the signed-in player stands in each ([] when signed out). The list is
// tagged with the player it was loaded for (owner, e.g. their email; the token by default), so one
// player never sees the previous player's list, while a refreshed token for the same player
// reloads it quietly in the background. A 401 needs no handling here: api.js signs the player out
// for every request.
function useLeagues(token, owner = token) {
  const [loaded, setLoaded] = useState({ owner: null, leagues: [], error: null });

  useEffect(() => {
    if (!token) return undefined;
    let cancelled = false;
    listLeagues(token).then(
      (next) => {
        if (!cancelled) setLoaded({ owner, leagues: next ?? [], error: null });
      },
      (err) => {
        if (!cancelled) {
          // A failed reload for the same player keeps the list already on screen.
          setLoaded((current) => ({
            owner,
            leagues: current.owner === owner ? current.leagues : [],
            error: err?.message ?? 'Could not load the leagues.',
          }));
        }
      },
    );
    return () => {
      cancelled = true;
    };
  }, [token, owner]);

  // Loads the list again after a change (a league joined, created or deleted). Resolves to the new
  // list, or null when the reload failed (the old list stays on screen).
  const reload = useCallback(async () => {
    if (!token) return [];
    try {
      const next = (await listLeagues(token)) ?? [];
      setLoaded({ owner, leagues: next, error: null });
      return next;
    } catch (err) {
      setLoaded((current) => ({
        owner,
        leagues: current.owner === owner ? current.leagues : [],
        error: err?.message ?? 'Could not load the leagues.',
      }));
      return null;
    }
  }, [token, owner]);

  const isCurrent = Boolean(token) && loaded.owner === owner;
  const leagues = isCurrent ? loaded.leagues : null;
  const error = isCurrent ? loaded.error : null;
  return useMemo(
    () => ({ leagues: leagues ?? [], error, isLoading: Boolean(token) && leagues === null, reload }),
    [leagues, error, token, reload],
  );
}

export default useLeagues;
