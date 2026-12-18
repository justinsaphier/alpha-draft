import { useCallback, useEffect, useMemo, useState } from 'react';
import { getStockStats } from '../../services/stockResearchService.js';

// Every stock with its last close, loaded once: { stocks, byTicker, isLoading, error, reload }.
export default function useStockPool(token) {
  const [state, setState] = useState({ stocks: [], isLoading: true, error: null });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let current = true;
    getStockStats(token).then(
      (stocks) => current && setState({ stocks: stocks ?? [], isLoading: false, error: null }),
      (err) => current && setState((old) => ({ ...old, isLoading: false, error: err.message })),
    );
    return () => {
      current = false;
    };
  }, [token, attempt]);

  const reload = useCallback(() => {
    setState((old) => ({ ...old, isLoading: true, error: null }));
    setAttempt((n) => n + 1);
  }, []);
  const byTicker = useMemo(() => new Map(state.stocks.map((s) => [s.ticker, s])), [state.stocks]);
  return { ...state, byTicker, reload };
}
