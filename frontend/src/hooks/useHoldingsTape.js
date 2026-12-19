import { useEffect, useMemo, useState } from 'react';
import { useLiveQuotes } from '../live/index.js';
import { getLiveBreakdown } from '../services/leagueService.js';

const NO_ITEMS = [];

// Your holdings in the chosen league for the ticker tape: [{ ticker, price, returnPct }].
// Empty before the season, for a viewer without a team, or when the request fails; the tape
// simply hides then. The month's start prices reload every minute; during market hours each
// price, and its return since the month began, ticks every second from the live quotes.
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
              startPrice: row.startPrice,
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

  const items = leagueId != null && token && loaded.leagueId === leagueId ? loaded.items : NO_ITEMS;
  const quotes = useLiveQuotes(items.map((item) => item.ticker));
  return useMemo(() => items.map((item) => withQuote(item, quotes[item.ticker])), [items, quotes]);
}

// A tape item at the live price: same return math as the server (live / start - 1), in percent.
function withQuote(item, quote) {
  const price = Number(quote?.price);
  const start = Number(item.startPrice);
  if (!quote || !Number.isFinite(price)) {
    return item;
  }
  const returnPct = Number.isFinite(start) && start !== 0 ? (price / start - 1) * 100 : item.returnPct;
  return { ...item, price, returnPct };
}

export default useHoldingsTape;
