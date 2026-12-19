import { useEffect, useState } from 'react';
import { useLiveQuotes } from '../live/index.js';
import { getTeamCalls } from '../services/leagueService.js';
import { scoreSheet } from '../utils/calls.js';

const NO_TICKERS = [];

// One team's calls for a month that has started, scored, ticking every second while the month is
// live: { sheet, rows, total, error }. Pass a null month to load nothing.
export default function useTeamSheet(leagueId, teamId, month, token) {
  const key = teamId == null || month == null ? null : `${leagueId}:${teamId}:${month}`;
  const [loaded, setLoaded] = useState({ key: null, sheet: null, error: null });

  useEffect(() => {
    if (key === null) return undefined;
    let cancelled = false;
    getTeamCalls(leagueId, teamId, month, token).then(
      (sheet) => {
        if (!cancelled) setLoaded({ key, sheet, error: null });
      },
      (err) => {
        if (!cancelled) setLoaded({ key, sheet: null, error: err.message });
      },
    );
    return () => {
      cancelled = true;
    };
  }, [key, leagueId, teamId, month, token]);

  const current = key !== null && loaded.key === key;
  const sheet = current ? loaded.sheet : null;
  const quotes = useLiveQuotes(sheet && !sheet.finished ? sheet.picks.map((pick) => pick.ticker) : NO_TICKERS);
  return { sheet, ...scoreSheet(sheet, quotes), error: current ? loaded.error : null };
}
