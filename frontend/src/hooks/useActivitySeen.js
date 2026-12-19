import { useCallback, useSyncExternalStore } from 'react';
import { useAuth } from '../auth/useAuth.js';
import { recall, remember } from '../utils/remembered.js';

// When each league's activity was last looked at on this browser: { [leagueId]: ms }. Kept per player,
// and shared by the bell and the feed, so reading the feed clears the bell at once.
const keyFor = (email) => `ad.activity.seen.${email ?? ''}`;
const EMPTY = {};
const listeners = new Set();
let cache = { key: null, text: null, value: EMPTY };

function read(key) {
  const text = recall(key);
  if (cache.key !== key || cache.text !== text) {
    let value = EMPTY;
    try {
      value = JSON.parse(text) ?? EMPTY;
    } catch {
      // Damaged or hand-edited: start over.
    }
    cache = { key, text, value };
  }
  return cache.value;
}

function subscribe(listener) {
  listeners.add(listener);
  window.addEventListener('storage', listener);
  return () => {
    listeners.delete(listener);
    window.removeEventListener('storage', listener);
  };
}

export default function useActivitySeen() {
  const { user } = useAuth();
  const key = keyFor(user?.email);
  const seen = useSyncExternalStore(subscribe, () => read(key));

  // Marks these events as seen, each in its own league.
  const markSeen = useCallback(
    (events) => {
      const before = read(key);
      const next = { ...before };
      for (const event of events) {
        next[event.leagueId] = Math.max(next[event.leagueId] ?? 0, new Date(event.at).getTime());
      }
      if (Object.keys(next).every((id) => next[id] === before[id])) return;
      remember(key, JSON.stringify(next));
      listeners.forEach((listener) => listener());
    },
    [key],
  );
  return { seen, markSeen };
}
