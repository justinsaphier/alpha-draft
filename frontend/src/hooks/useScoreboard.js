import { useCallback, useMemo, useState } from 'react';
import { useLiveQuotes } from '../live/index.js';
import { getScoreboard } from '../services/homeService.js';
import { boardTickers, liveBoard } from '../utils/scoreboard.js';
import usePolling from './usePolling.js';

const RELOAD_MS = 60_000;

// This month's scoreboard: { board, error, reload }. The calls and stored closes reload every minute;
// between those, the points and the order follow the live quotes second by second.
export default function useScoreboard(leagueId, token) {
  const [loaded, setLoaded] = useState({ leagueId: null, board: null, error: null });

  const reload = useCallback(
    () =>
      getScoreboard(leagueId, token).then(
        (board) => setLoaded({ leagueId, board, error: null }),
        (err) =>
          // A failed reload keeps the board already on screen.
          setLoaded((old) => ({ leagueId, board: old.leagueId === leagueId ? old.board : null, error: err.message })),
      ),
    [leagueId, token],
  );
  usePolling(reload, RELOAD_MS, { key: leagueId });

  const stored = loaded.leagueId === leagueId ? loaded.board : null;
  const tickers = useMemo(() => boardTickers(stored), [stored]);
  const quotes = useLiveQuotes(tickers);
  const board = useMemo(() => liveBoard(stored, quotes), [stored, quotes]);
  return { board, error: loaded.leagueId === leagueId ? loaded.error : null, reload };
}
