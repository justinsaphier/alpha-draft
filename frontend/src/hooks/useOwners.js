import { useCallback, useEffect, useState } from 'react';
import { getOwners } from '../services/leagueService.js';

// While a draft is running, picks land every few seconds to minutes.
const DRAFT_POLL_MS = 15_000;

// Who has each stock in a league: { ownersByTicker, error, reload }. ownersByTicker is
// { AAPL: { teamId, name, color } }, or null until it has loaded (or when it could not be): nothing
// may be called available before that. Outside a league (leagueId null) it stays null.
export default function useOwners(leagueId, token, isDrafting) {
  const [state, setState] = useState({ leagueId: null, owners: null, error: null });

  const load = useCallback(() => {
    if (leagueId == null) return;
    getOwners(leagueId, token).then(
      (rows) => {
        const owners = Object.fromEntries(
          (Array.isArray(rows) ? rows : []).map((row) => [
            row.ticker,
            { teamId: row.teamId, name: row.teamName, color: row.teamColor },
          ]),
        );
        setState({ leagueId, owners, error: null });
      },
      (err) => {
        // A failed refresh keeps the owners already on screen.
        setState((last) => (last.leagueId === leagueId && last.owners ? last : { leagueId, owners: null, error: err.message }));
      },
    );
  }, [leagueId, token]);

  useEffect(() => {
    load();
    if (!isDrafting) return undefined;
    const timer = setInterval(load, DRAFT_POLL_MS);
    return () => clearInterval(timer);
  }, [load, isDrafting]);

  const current = leagueId != null && state.leagueId === leagueId;
  return { ownersByTicker: current ? state.owners : null, error: current ? state.error : null, reload: load };
}
