import { useCallback, useEffect, useRef, useState } from 'react';
import { getCalls, submitCalls } from '../services/leagueService.js';
import { copyPreviousCalls, saveDraftCalls } from '../services/teamService.js';

const SAVE_AFTER_MS = 700;
const NOTHING = { key: null, sheet: null, directions: {}, levered: null, error: null, saving: 'idle', saveError: null, notice: null };

const callsOf = (sheet) => ({
  directions: Object.fromEntries(sheet.picks.map((pick) => [pick.ticker, pick.direction ?? 'LONG'])),
  levered: sheet.levered,
});

// Your calls for one month, saved as you change them.
//   sheet                 the month as the server has it; its picks are that month's roster
//   directions, levered   the calls on the screen, which may be ahead of the server
//   saving                'idle', 'waiting' (changed, about to save), 'saving', 'saved' or 'failed'
//   error / saveError     the sheet did not load / the last change did not save
//   notice                why the calls on the screen were replaced (the roster changed, or the month locked)
// Changes save one request at a time, so an older save can never land on top of a newer one.
export default function useCallSheet(leagueId, month, token) {
  const key = month == null ? null : `${leagueId}:${month}`;
  const [state, setState] = useState(NOTHING);
  const [attempt, setAttempt] = useState(0);
  const tokenRef = useRef(token);
  useEffect(() => {
    tokenRef.current = token;
  });
  // The open month being edited: its calls, how many changes were made and how many are saved.
  const job = useRef(null);

  const patch = useCallback((jobKey, changes) => {
    setState((old) => (old.key === jobKey ? { ...old, ...(typeof changes === 'function' ? changes(old) : changes) } : old));
  }, []);

  const show = useCallback((jobKey, sheet, extra = {}) => {
    const calls = callsOf(sheet);
    job.current = { key: jobKey, leagueId, month: sheet.month, ...calls, version: 0, saved: 0, timer: null, running: null };
    setState({ ...NOTHING, key: jobKey, sheet, ...calls, ...extra });
  }, [leagueId]);

  // Saves until nothing is left to save; resolves to whether that worked.
  const flush = useCallback((work) => {
    if (!work) return Promise.resolve(true);
    clearTimeout(work.timer);
    if (work.running) return work.running;
    if (work.saved === work.version) return Promise.resolve(true);
    work.running = (async () => {
      try {
        while (work.saved !== work.version) {
          const { version } = work;
          patch(work.key, { saving: 'saving', saveError: null });
          const sheet = await saveDraftCalls(work.leagueId, work.month, work.directions, work.levered, tokenRef.current);
          work.saved = version;
          patch(work.key, { sheet, saving: work.saved === work.version ? 'saved' : 'saving' });
        }
        return true;
      } catch (err) {
        if (err?.status === 409) {
          // A trade changed this roster, or the month has locked: show how things stand now.
          const fresh = await getCalls(work.leagueId, work.month, tokenRef.current).catch(() => null);
          if (fresh && job.current === work) {
            show(work.key, fresh, { notice: err.message });
            return false;
          }
        }
        patch(work.key, { saving: 'failed', saveError: err.message });
        return false;
      } finally {
        work.running = null;
      }
    })();
    return work.running;
  }, [patch, show]);

  useEffect(() => {
    if (key === null) return undefined;
    let cancelled = false;
    getCalls(leagueId, month, tokenRef.current).then(
      (sheet) => {
        if (!cancelled) show(key, sheet);
      },
      (err) => {
        if (!cancelled) setState({ ...NOTHING, key, error: err.message });
      },
    );
    return () => {
      cancelled = true;
      // Leaving the month (or the page) saves a change that was still waiting.
      flush(job.current);
      job.current = null;
    };
  }, [key, leagueId, month, show, flush, attempt]);

  useEffect(() => {
    const onHide = () => {
      if (document.visibilityState === 'hidden') flush(job.current);
    };
    document.addEventListener('visibilitychange', onHide);
    return () => document.removeEventListener('visibilitychange', onHide);
  }, [flush]);

  const setCalls = useCallback((directions, levered) => {
    const work = job.current;
    if (!work) return;
    Object.assign(work, { directions, levered, version: work.version + 1 });
    clearTimeout(work.timer);
    work.timer = setTimeout(() => flush(work), SAVE_AFTER_MS);
    patch(work.key, (old) => ({ directions, levered, saving: old.saving === 'saving' ? 'saving' : 'waiting', notice: null }));
  }, [flush, patch]);

  const setDirection = useCallback((ticker, direction) => {
    const work = job.current;
    if (work) setCalls({ ...work.directions, [ticker]: direction }, work.levered);
  }, [setCalls]);

  const setLevered = useCallback((ticker) => {
    if (job.current) setCalls(job.current.directions, ticker);
  }, [setCalls]);

  // Both throw an Error with a message for the player; submit resolves to false when the calls could
  // not be saved first (the page already says why).
  const submit = useCallback(async () => {
    const work = job.current;
    if (!work || !(await flush(work))) return false;
    const sheet = await submitCalls(work.leagueId, work.month, tokenRef.current);
    patch(work.key, { sheet, saving: 'idle' });
    return true;
  }, [flush, patch]);

  // Resolves to the calls that were replaced, for an undo.
  const copyPrevious = useCallback(async () => {
    const work = job.current;
    const before = { directions: work.directions, levered: work.levered };
    await flush(work);
    const sheet = await copyPreviousCalls(work.leagueId, work.month, tokenRef.current);
    if (job.current?.key === work.key) show(work.key, sheet, { saving: 'saved' });
    return before;
  }, [flush, show]);

  return {
    ...(state.key === key ? state : NOTHING),
    isLoading: key !== null && state.key !== key,
    setDirection,
    setLevered,
    setCalls,
    submit,
    copyPrevious,
    retrySave: () => flush(job.current),
    reload: () => {
      setState(NOTHING);
      setAttempt((n) => n + 1);
    },
  };
}
