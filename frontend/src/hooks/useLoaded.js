import { useCallback, useEffect, useRef, useState } from 'react';

// Loads something to read: { data, error, status, isLoading, reload }. load runs again when key
// changes; a null key loads nothing. While another key with the same scope loads, the old data stays
// (isLoading is true), so changing month does not blank the page.
export default function useLoaded(key, load, scope = key) {
  const [loaded, setLoaded] = useState({ key: null, scope: null, data: null, error: null, status: null });
  const [attempt, setAttempt] = useState(0);
  const loadRef = useRef(load);
  useEffect(() => {
    loadRef.current = load;
  });

  useEffect(() => {
    if (key == null) return undefined;
    let cancelled = false;
    loadRef.current().then(
      (data) => {
        if (!cancelled) setLoaded({ key, scope, data, error: null, status: null });
      },
      (err) => {
        if (!cancelled) setLoaded({ key, scope, data: null, error: err.message, status: err.status ?? null });
      },
    );
    return () => {
      cancelled = true;
    };
  }, [key, scope, attempt]);

  const reload = useCallback(() => setAttempt((n) => n + 1), []);
  const current = loaded.key === key;
  return {
    data: key != null && loaded.scope === scope ? loaded.data : null,
    error: current ? loaded.error : null,
    status: current ? loaded.status : null,
    isLoading: key != null && !current,
    reload,
  };
}
