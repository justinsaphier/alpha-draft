import { paths } from '../routes/paths.js';

// How each kind of event looks and where it leads. A kind this version does not know gets the default.
const KINDS = {
  PICK: { icon: 'draft', to: (id) => paths.draft(id) },
  DRAFT: { icon: 'draft', to: (id) => paths.draft(id) },
  CALLS: { icon: 'calls' },
  LOCK: { icon: 'calls' },
  SEASON: { icon: 'stocks' },
  SCORE: { icon: 'standings', to: (id, event) => (event.month == null ? paths.standings(id) : paths.recap(id, event.month + 1)) },
  TROPHY: { icon: 'trophy', to: (id) => paths.standings(id) },
  TRADE: { icon: 'trades', to: (id) => paths.transactions(id) },
  VETO: { icon: 'trades', to: (id) => paths.transactions(id) },
  ADD: { icon: 'plus', to: (id) => paths.transactions(id) },
  DROP: { icon: 'close', to: (id) => paths.transactions(id) },
  WAIVER: { icon: 'trades', to: (id) => paths.transactions(id) },
  REQUEST: { icon: 'user', to: (id) => `${paths.leagueSettings(id)}?section=players` },
  JOIN: { icon: 'user' },
  LEAVE: { icon: 'user' },
  REMOVE: { icon: 'user' },
  OVERRIDE: { icon: 'settings', to: (id) => paths.standings(id) },
  SETTINGS: { icon: 'settings' },
  INVITE: { icon: 'settings' },
};

export const eventIcon = (event) => KINDS[event.type]?.icon ?? 'leagues';
export const eventLink = (event) => KINDS[event.type]?.to?.(event.leagueId, event) ?? paths.leagueHome(event.leagueId);

// Adds a fresh first page to the events on screen, newest first and without repeats.
export function mergeEvents(fresh, shown) {
  const ids = new Set(fresh.map((event) => event.id));
  return [...fresh, ...shown.filter((event) => !ids.has(event.id))];
}

const DAY_MS = 86_400_000;

// Events you have not seen: after the moment you last looked at that league (seen: { [leagueId]: ms }).
// A league never looked at counts its last day only, so a first visit is not greeted with 30 alerts.
// Your own team's doings are never news to you.
export function unseenEvents(events, seen, now = Date.now()) {
  return events.filter((event) => !event.mine && new Date(event.at).getTime() > (seen[event.leagueId] ?? now - DAY_MS));
}
