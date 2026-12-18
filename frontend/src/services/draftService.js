import { call } from './api.js';

// The draft room. Every answer about the board is the whole board: { status, picks, currentOverall,
// onTheClock, onTheClockUntil, myTurn, myNextOverall, picksUntilMyTurn, myAutodraft, serverTime, ... }.
const draft = (leagueId) => `/leagues/${leagueId}/draft`;

export const getDraft = (leagueId, token, signal) => call(draft(leagueId), { token, signal });
export const makePick = (leagueId, ticker, token) =>
  call(`${draft(leagueId)}/picks`, { method: 'POST', token, body: { ticker } });

// Your own queue, best first: { tickers, dropped }. dropped lists stocks that can no longer be drafted.
export const getQueue = (leagueId, token) => call(`${draft(leagueId)}/queue`, { token });
export const saveQueue = (leagueId, tickers, token) =>
  call(`${draft(leagueId)}/queue`, { method: 'PUT', token, body: { tickers } });

export const setAutodraft = (leagueId, enabled, token) =>
  call(`${draft(leagueId)}/autodraft`, { method: 'PUT', token, body: { enabled } });
