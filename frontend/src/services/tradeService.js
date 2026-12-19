import { call } from './api.js';

const league = (id) => `/leagues/${id}`;

// Trades
export const getTrades = (leagueId, token) => call(`${league(leagueId)}/trades`, { token });
export const getPendingTradeCount = (leagueId, token) => call(`${league(leagueId)}/trades/pending-count`, { token });
export const getTradeRosters = (leagueId, token) => call(`${league(leagueId)}/trades/rosters`, { token });
// offer: { toTeamId, give: [tickers], get: [tickers], message, counterTo }
export const proposeTrade = (leagueId, offer, token) => call(`${league(leagueId)}/trades`, { method: 'POST', token, body: offer });

const answer = (action) => (leagueId, tradeId, token) =>
  call(`${league(leagueId)}/trades/${tradeId}/${action}`, { method: 'POST', token });
export const acceptTrade = answer('accept');
export const rejectTrade = answer('reject');
export const cancelTrade = answer('cancel');
export const vetoTrade = (leagueId, tradeId, reason, token) =>
  call(`${league(leagueId)}/trades/${tradeId}/veto`, { method: 'POST', token, body: { reason } });

export const getTradeSettings = (leagueId, token) => call(`${league(leagueId)}/trades/settings`, { token });
export const saveTradeSettings = (leagueId, settings, token) =>
  call(`${league(leagueId)}/trades/settings`, { method: 'PUT', token, body: settings });

// Free agents
export const getFreeAgents = (leagueId, token) => call(`${league(leagueId)}/free-agents`, { token });
export const addStock = (leagueId, add, drop, token) =>
  call(`${league(leagueId)}/moves`, { method: 'POST', token, body: { add, drop } });
export const claimStock = (leagueId, add, drop, token) =>
  call(`${league(leagueId)}/moves`, { method: 'POST', token, body: { add, drop, claim: true } });
export const cancelClaim = (leagueId, claimId, token) =>
  call(`${league(leagueId)}/moves/claims/${claimId}/cancel`, { method: 'POST', token });

export const getTransactions = (leagueId, page, token) => call(`${league(leagueId)}/transactions?page=${page}`, { token });
