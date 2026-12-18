import { useCallback, useEffect, useRef, useState } from 'react';
import { getQueue, saveQueue } from '../../services/draftService.js';

// Your draft queue: { tickers, isLoading, error, change, reload }. change(list => nextList) shows the new
// order at once and saves it in the background. Only one save runs at a time, and the last order always
// wins, so quick presses on the arrows cannot end up saved out of order. A save that fails puts the last
// saved queue back and calls onFailed(message). enabled is false for someone without a team.
export default function useDraftQueue(leagueId, token, enabled, onFailed) {
  const [tickers, setTickers] = useState([]);
  const [status, setStatus] = useState({ loaded: false, error: null });
  const state = useRef({ shown: [], saved: [], saving: false, changed: false });
  const onFailedRef = useRef(onFailed);
  useEffect(() => {
    onFailedRef.current = onFailed;
  });

  const show = useCallback((next) => {
    state.current.shown = next;
    setTickers(next);
  }, []);

  const reload = useCallback(() => {
    const queue = state.current;
    if (queue.saving) return;
    const before = queue.shown;
    getQueue(leagueId, token).then(
      ({ tickers: loaded }) => {
        setStatus({ loaded: true, error: null });
        // Edited while it loaded: that edit is newer.
        if (queue.saving || queue.shown !== before) return;
        queue.saved = loaded;
        show(loaded);
      },
      (err) => setStatus((old) => ({ ...old, error: err.message })),
    );
  }, [leagueId, token, show]);

  useEffect(() => {
    if (!enabled) return undefined;
    reload();
    // It may have been changed on another device.
    const onVisible = () => {
      if (!document.hidden) reload();
    };
    document.addEventListener('visibilitychange', onVisible);
    return () => document.removeEventListener('visibilitychange', onVisible);
  }, [enabled, reload]);

  const change = useCallback(
    async (edit) => {
      const queue = state.current;
      const next = edit(queue.shown);
      if (next === queue.shown) return;
      show(next);
      queue.changed = true;
      if (queue.saving) return;
      queue.saving = true;
      while (queue.changed) {
        queue.changed = false;
        try {
          const { tickers: kept } = await saveQueue(leagueId, queue.shown, token);
          queue.saved = kept;
          if (!queue.changed) show(kept);
        } catch (err) {
          if (!queue.changed) {
            show(queue.saved);
            onFailedRef.current?.(err.message);
          }
        }
      }
      queue.saving = false;
    },
    [leagueId, token, show],
  );

  const isLoading = enabled && !status.loaded && !status.error;
  return { tickers, isLoading, error: status.error, change, reload };
}
