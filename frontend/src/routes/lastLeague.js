import { parseId } from './paths.js';

// The league the player last opened, so "/" can take them straight back to it. Same key the old
// league picker used, so returning players keep their choice.
const KEY = 'alphaDraft.leagueId';

export function readLastLeagueId() {
  try {
    return parseId(window.localStorage.getItem(KEY));
  } catch {
    return null;
  }
}

export function rememberLeague(leagueId) {
  if (parseId(leagueId) == null) return;
  try {
    window.localStorage.setItem(KEY, String(leagueId));
  } catch {
    // Storage unavailable: "/" falls back to the league list.
  }
}

// Forgets the league only if it is the remembered one (for example after it was deleted).
export function forgetLeague(leagueId) {
  try {
    if (readLastLeagueId() === Number(leagueId)) window.localStorage.removeItem(KEY);
  } catch {
    // Nothing to forget.
  }
}
