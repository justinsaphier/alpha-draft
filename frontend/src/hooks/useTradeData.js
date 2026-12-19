import { useCallback, useEffect, useRef, useState } from 'react';

// Loads one trade screen's data and reloads it when the player comes back to the tab, since offers
// are answered and expire while they are away. load must be stable (useCallback).
export default function useTradeData(load, onUnauthorized) {
  const [state, setState] = useState({ data: null, error: null, status: null, isLoading: true });
  const latest = useRef(0);
  const onUnauthorizedRef = useRef(onUnauthorized);
  useEffect(() => {
    onUnauthorizedRef.current = onUnauthorized;
  });

  const reload = useCallback(() => {
    latest.current += 1;
    const request = latest.current;
    return load().then(
      (data) => {
        if (request === latest.current) setState({ data, error: null, status: null, isLoading: false });
      },
      (err) => {
        if (err?.status === 401) onUnauthorizedRef.current?.();
        // A failed refresh keeps what is already on the screen.
        if (request === latest.current) setState((old) => ({ data: old.data, error: err.message, status: err.status, isLoading: false }));
      },
    );
  }, [load]);

  useEffect(() => {
    reload();
    const onVisible = () => {
      if (document.visibilityState === 'visible') reload();
    };
    document.addEventListener('visibilitychange', onVisible);
    return () => {
      latest.current += 1;
      document.removeEventListener('visibilitychange', onVisible);
    };
  }, [reload]);

  return { ...state, reload };
}
