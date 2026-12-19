import { call } from './api.js';

const league = (id) => `/leagues/${id}`;

// Every scored month, newest first: [{ month, label, scoredAt, winners, points }]. Members only.
export const getRecaps = (leagueId, token) => call(`${league(leagueId)}/recaps`, { token });

// One scored month's story. month is 0-based here and 1-based in the page's address.
export const getRecap = (leagueId, month, token) => call(`${league(leagueId)}/recaps/${month}`, { token });

// The rankings after a month (0-based), or after the latest scored one.
export const getPowerRankings = (leagueId, month, token) =>
  call(`${league(leagueId)}/power-rankings${month == null ? '' : `?month=${month}`}`, { token });
