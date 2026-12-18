import { call } from './api.js';

// Research on one stock or the whole pool. Returns are percentages (6.2 means +6.2%), and null when
// the stored prices do not reach back that far.
const stock = (ticker) => `/stocks/${encodeURIComponent(ticker)}`;

// One row per stock: [{ stockId, ticker, name, sector, lastClose, lastCloseDate, week, month, threeMonth, ytd }]
export const getStockStats = (token) => call('/stocks/stats', { token });

// Daily closes, oldest first: { ticker, range, closes: [{ date, close }], change }
export const getStockHistory = (ticker, range, token, signal) =>
  call(`${stock(ticker)}/history?range=${range}`, { token, signal });

// Everything the stock card shows. With a league, its league field says who has the stock there.
export const getStockCard = (ticker, leagueId, token) =>
  call(`${stock(ticker)}/card${leagueId == null ? '' : `?leagueId=${encodeURIComponent(leagueId)}`}`, { token });

// The headlines alone, for a card that came back with newsPending.
export const getStockNews = (ticker, token) => call(`${stock(ticker)}/news`, { token });

// The stock in one league: { ownership, months, leagueStatus, ... }. Members only (403 otherwise).
export const getLeagueStock = (leagueId, ticker, token) =>
  call(`/leagues/${encodeURIComponent(leagueId)}/stocks/${encodeURIComponent(ticker)}`, { token });

// Admins can rewrite a company's description, or go back to the original. Both answer with the profile.
const blurb = (ticker) => `/admin/stocks/${encodeURIComponent(ticker)}/blurb`;
export const saveBlurb = (ticker, text, token) => call(blurb(ticker), { method: 'PUT', token, body: { blurb: text } });
export const restoreBlurb = (ticker, token) => call(blurb(ticker), { method: 'DELETE', token });
