import { call } from './api.js';

// The league home's own endpoints: this month's scores, the activity feed and the message board.
const league = (id) => `/leagues/${id}`;

export const getScoreboard = (leagueId, token) => call(`${league(leagueId)}/scoreboard`, { token });

// before is the id of the last event already shown, or null for the newest.
export const getActivity = (leagueId, { before = null, limit = 10 } = {}, token) =>
  call(`${league(leagueId)}/activity?limit=${limit}${before == null ? '' : `&before=${before}`}`, { token });
// The latest from every league you play in, for the bell.
export const getMyActivity = (token) => call('/leagues/activity', { token });

// The latest messages, the ones after an id, or the page before one.
export const getMessages = (leagueId, { after = null, before = null } = {}, token) => {
  const query = after != null ? `?after=${after}` : before != null ? `?before=${before}` : '';
  return call(`${league(leagueId)}/messages${query}`, { token });
};
export const postMessage = (leagueId, body, token) =>
  call(`${league(leagueId)}/messages`, { method: 'POST', token, body: { body } });
export const deleteMessage = (leagueId, messageId, token) =>
  call(`${league(leagueId)}/messages/${messageId}`, { method: 'DELETE', token });
