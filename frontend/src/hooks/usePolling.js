import { useEffect, useRef } from 'react';

// Runs load() now and then every `ms`, but only while the tab is in view; coming back to the tab runs
// it at once. load may change between renders without restarting the clock. Restarts when `key` changes
// (for example another league). Pass immediate: false when something else does the first load.
export default function usePolling(load, ms, { key = '', immediate = true } = {}) {
  const loadRef = useRef(load);
  useEffect(() => {
    loadRef.current = load;
  });

  useEffect(() => {
    const run = () => {
      if (document.visibilityState !== 'hidden') loadRef.current();
    };
    if (immediate) loadRef.current();
    const timer = setInterval(run, ms);
    document.addEventListener('visibilitychange', run);
    return () => {
      clearInterval(timer);
      document.removeEventListener('visibilitychange', run);
    };
  }, [ms, key, immediate]);
}
