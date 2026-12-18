import { call } from './api.js';

// Every league call names the league it is about.
const league = (id) => `/leagues/${id}`;
const manage = (id) => `/leagues/${id}/manage`;

export const listLeagues = (token) => call('/leagues', { token });
export const getLeague = (leagueId, token) => call(league(leagueId), { token });
export const joinLeague = (leagueId, teamName, token) =>
  call(`${league(leagueId)}/join`, { method: 'POST', token, body: { teamName } });
export const getDraft = (leagueId, token) => call(`${league(leagueId)}/draft`, { token });
export const pickStock = (leagueId, ticker, token) =>
  call(`${league(leagueId)}/draft/picks`, { method: 'POST', token, body: { ticker } });
export const getOwners = (leagueId, token) => call(`${league(leagueId)}/owners`, { token });
export const getStandings = (leagueId, token) => call(`${league(leagueId)}/standings`, { token });
export const getLiveBreakdown = (leagueId, token) => call(`${league(leagueId)}/live`, { token });
export const getCalls = (leagueId, month, token) => call(`${league(leagueId)}/calls/${month}`, { token });
export const saveCalls = (leagueId, month, directions, levered, token) =>
  call(`${league(leagueId)}/calls/${month}`, { method: 'PUT', token, body: { directions, levered } });
export const submitCalls = (leagueId, month, token) =>
  call(`${league(leagueId)}/calls/${month}/submit`, { method: 'POST', token });
export const getTeamCalls = (leagueId, teamId, month, token) =>
  call(`${league(leagueId)}/teams/${teamId}/calls/${month}`, { token });

// Running a league, for its commissioner or the site admin. The backend checks who is asking.
export const getManageView = (leagueId, token) => call(manage(leagueId), { token });
export const updateLeagueSettings = (leagueId, settings, token) =>
  call(`${manage(leagueId)}/settings`, { method: 'PUT', token, body: settings });
export const setSeasonLength = (leagueId, months, token) =>
  call(`${manage(leagueId)}/season-length`, { method: 'PUT', token, body: { months } });
export const setFirstMonth = (leagueId, firstMonth, token) =>
  call(`${manage(leagueId)}/first-month`, { method: 'PUT', token, body: { firstMonth } });
export const acceptTeam = (leagueId, teamId, token) =>
  call(`${manage(leagueId)}/teams/${teamId}/accept`, { method: 'POST', token });
export const rejectTeam = (leagueId, teamId, token) =>
  call(`${manage(leagueId)}/teams/${teamId}/reject`, { method: 'POST', token });
export const removeTeam = (leagueId, teamId, token) =>
  call(`${manage(leagueId)}/teams/${teamId}`, { method: 'DELETE', token });
export const makeNewInvite = (leagueId, token) => call(`${manage(leagueId)}/invite`, { method: 'POST', token });
export const transferCommissioner = (leagueId, teamId, token) =>
  call(`${manage(leagueId)}/commissioner`, { method: 'POST', token, body: { teamId } });
export const startDraftNow = (leagueId, token) => call(`${manage(leagueId)}/draft/start`, { method: 'POST', token });
export const startSeason = (leagueId, token) => call(`${manage(leagueId)}/season/start`, { method: 'POST', token });
export const finalizeMonth = (leagueId, token) => call(`${manage(leagueId)}/months/finalize`, { method: 'POST', token });
export const setClosePrice = (leagueId, ticker, month, close, token) =>
  call(`${manage(leagueId)}/snapshots/${encodeURIComponent(ticker)}/${month}`, { method: 'PUT', token, body: { close } });
export const clearClosePrice = (leagueId, ticker, month, token) =>
  call(`${manage(leagueId)}/snapshots/${encodeURIComponent(ticker)}/${month}`, { method: 'DELETE', token });
export const deleteLeague = (leagueId, confirmName, token) =>
  call(`${manage(leagueId)}/delete`, { method: 'POST', token, body: { confirmName } });
