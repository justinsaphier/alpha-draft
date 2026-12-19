import { useCallback, useEffect, useState } from 'react';
import { getTeam } from '../services/teamService.js';

// A team's page with the roster of one month (null for the live one): { team, error, status, isLoading,
// reload }. Changing the month keeps the old roster on screen until the new one arrives.
export default function useTeamDetail(leagueId, teamId, month, token) {
  const key = `${leagueId}:${teamId}`;
  const [loaded, setLoaded] = useState({ key: null, team: null, error: null, status: null });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    if (teamId == null) return undefined;
    let cancelled = false;
    getTeam(leagueId, teamId, month, token).then(
      (team) => {
        if (!cancelled) setLoaded({ key, team, error: null, status: null });
      },
      (err) => {
        if (!cancelled) {
          setLoaded((old) => ({ key, team: old.key === key ? old.team : null, error: err.message, status: err.status ?? null }));
        }
      },
    );
    return () => {
      cancelled = true;
    };
  }, [key, leagueId, teamId, month, token, attempt]);

  const reload = useCallback(() => setAttempt((n) => n + 1), []);
  const current = loaded.key === key;
  return {
    team: current ? loaded.team : null,
    error: current ? loaded.error : null,
    status: current ? loaded.status : null,
    isLoading: teamId != null && !current,
    reload,
  };
}
