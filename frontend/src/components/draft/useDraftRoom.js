import { useCallback, useEffect, useRef, useState } from 'react';
import { getDraft } from '../../services/draftService.js';
import { pollDelay } from './draftMath.js';

// The board, kept up to date: { draft, error, offset, refresh, apply }.
//   offset   add it to Date.now() for the server's time, so a wrong clock on this device doesn't matter
//   refresh  loads the board now
//   apply    shows a board that an action (a pick) answered with
// The next load is planned only after the last one finished, so a slow server never piles up requests,
// and nothing re-renders when the board has not changed.
export default function useDraftRoom(leagueId, token) {
  const [draft, setDraft] = useState(null);
  const [error, setError] = useState(null);
  const [offset, setOffset] = useState(0);
  const loop = useRef({ load: () => {}, apply: () => {} });

  useEffect(() => {
    let stopped = false;
    let timer = null;
    let request = null;
    let startedAt = 0;
    let shown = null;
    let shownKey = null;
    let clock = { offset: 0, trip: Infinity };

    function readClock(serverTime, sentAt) {
      const server = Date.parse(serverTime);
      if (Number.isNaN(server)) return;
      const receivedAt = Date.now();
      const trip = receivedAt - sentAt;
      const measured = server - (sentAt + receivedAt) / 2;
      // The quickest answer measures best. A big jump means this device's clock was changed.
      if (trip <= clock.trip || Math.abs(measured - clock.offset) > trip / 2 + 1000) {
        const settled = Math.abs(measured - clock.offset) < 250;
        clock = { offset: settled ? clock.offset : measured, trip };
        setOffset(clock.offset);
      }
    }

    function show(next, sentAt) {
      if (sentAt != null) readClock(next.serverTime, sentAt);
      const key = JSON.stringify({ ...next, serverTime: null });
      shown = next;
      if (key !== shownKey) {
        shownKey = key;
        setDraft(next);
      }
      setError(null);
    }

    function plan() {
      clearTimeout(timer);
      const delay = stopped ? null : pollDelay(shown, document.hidden, Date.now() + clock.offset);
      if (delay != null) timer = setTimeout(load, delay);
    }

    async function load() {
      clearTimeout(timer);
      request?.abort();
      const mine = new AbortController();
      request = mine;
      startedAt = Date.now();
      try {
        const next = await getDraft(leagueId, token, mine.signal);
        if (mine.signal.aborted) return;
        show(next, startedAt);
      } catch (err) {
        if (mine.signal.aborted) return;
        setError(err.message);
      }
      request = null;
      plan();
    }

    function apply(next) {
      // A load already on its way may have been answered before the pick: ignore it.
      request?.abort();
      request = null;
      show(next);
      plan();
    }

    function onVisible() {
      if (document.hidden) plan();
      else load();
    }
    function onFocus() {
      if (!document.hidden && Date.now() - startedAt > 1500) load();
    }

    loop.current = { load, apply };
    load();
    document.addEventListener('visibilitychange', onVisible);
    window.addEventListener('focus', onFocus);
    return () => {
      stopped = true;
      clearTimeout(timer);
      request?.abort();
      document.removeEventListener('visibilitychange', onVisible);
      window.removeEventListener('focus', onFocus);
    };
  }, [leagueId, token]);

  const refresh = useCallback(() => loop.current.load(), []);
  const apply = useCallback((next) => loop.current.apply(next), []);
  return { draft, error, offset, refresh, apply };
}
