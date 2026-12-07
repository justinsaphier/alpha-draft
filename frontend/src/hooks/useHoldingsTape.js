import { useEffect, useState } from 'react';
import { getLiveBreakdown } from '../services/leagueService.js';

// Your holdings in the chosen league for the ticker tape: [{ ticker, price, returnPct }].
// Empty before the season, for a viewer without a team, or when the request fails; the tape
// simply hides then. Reloads every minute.
function useHoldingsTape(leagueId, token) {
  // Tagged with the league it belongs to, so switching leagues never shows the old league's tape.
  const [loaded, setLoaded] = useState({ leagueId: null, items: [] });

  useEffect(() => {
    if (leagueId == null || !token) {
      return undefined;
    }
    let cancelled = false;
    const load = () =>
      getLiveBreakdown(leagueId, token)
        .then((rows) => {
          if (cancelled) return;
          setLoaded({
            leagueId,
            items: (Array.isArray(rows) ? rows : []).map((row) => ({
              ticker: row.ticker,
              price: row.livePrice,
              returnPct: row.livePrice == null ? null : row.returnPct,
            })),
          });
        })
        .catch(() => {
          if (!cancelled) setLoaded({ leagueId, items: [] });
        });
    load();
    const timer = setInterval(load, 60_000);
    return () => {
      cancelled = true;
      clearInterval(timer);
    };
  }, [leagueId, token]);

  return leagueId != null && token && loaded.leagueId === leagueId ? loaded.items : [];
}

export default useHoldingsTape;
