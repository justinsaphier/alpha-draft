import { call } from './api.js';

const league = (id) => `/leagues/${id}`;

// A team's page. month (0-based) picks whose month's roster to show; without it, the live one.
export const getTeam = (leagueId, teamId, month, token) =>
  call(`${league(leagueId)}/teams/${teamId}${month == null ? '' : `?month=${month}`}`, { token });

// How a month's calls compare with perfect ones. Only for months that have started.
export const getWhatIf = (leagueId, teamId, month, token) =>
  call(`${league(leagueId)}/teams/${teamId}/whatif/${month}`, { token });

// Keeps the calls as they stand without submitting them; levered may be null.
export const saveDraftCalls = (leagueId, month, directions, levered, token) =>
  call(`${league(leagueId)}/calls/${month}/draft`, { method: 'PUT', token, body: { directions, levered } });

export const copyPreviousCalls = (leagueId, month, token) =>
  call(`${league(leagueId)}/calls/${month}/copy-previous`, { method: 'POST', token });
