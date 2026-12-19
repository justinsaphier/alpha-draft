import { call } from './api.js';

const invite = (code) => `/invites/${encodeURIComponent(code)}`;

// Starts a league with the caller as commissioner. body: { name, leagueSize, firstMonth, seasonMonths,
// pickSeconds, draftAt, teamName, teamColor }. Resolves to the league's summary.
export const startLeague = (body, token) => call('/leagues', { method: 'POST', token, body });

// What an invite link leads to. Works signed out; with a token it also says myStatus.
export const previewInvite = (code, token, signal) => call(invite(code), { token, signal });

// Joins at once and resolves to the league's summary.
export const joinByInvite = (code, { teamName, teamColor }, token) =>
  call(`${invite(code)}/join`, { method: 'POST', token, body: { teamName, teamColor } });

// Your own place in a league.
export const updateMyTeam = (leagueId, { name, color }, token) =>
  call(`/leagues/${leagueId}/my-team`, { method: 'PUT', token, body: { name, color } });
export const leaveLeague = (leagueId, token) => call(`/leagues/${leagueId}/leave`, { method: 'POST', token });

// What each of your leagues needs next: the draft clock, calls owed, your rank, players waiting.
export const getLeagueOverview = (token) => call('/leagues/overview', { token });

export const getSiteStats = (token) => call('/admin/stats', { token });
