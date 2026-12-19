// Small per-browser notes, such as a checklist that was closed. Storage can be off (private windows),
// and then nothing is remembered.
export function remember(key, value = '1') {
  try {
    window.localStorage.setItem(key, value);
  } catch {
    // Not worth an error.
  }
}

export function recall(key) {
  try {
    return window.localStorage.getItem(key);
  } catch {
    return null;
  }
}

export const sawStandingsKey = (leagueId) => `ad.onboarding.standings.${leagueId}`;
export const checklistClosedKey = (leagueId) => `ad.onboarding.dismissed.${leagueId}`;
export const recapClosedKey = (leagueId, month) => `ad.recap.dismissed.${leagueId}.${month}`;
