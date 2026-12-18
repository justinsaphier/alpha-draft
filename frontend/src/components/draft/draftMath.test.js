import { describe, expect, test } from 'vitest';
import { clockText, matches, moved, nextPickText, pollDelay, sortStocks } from './draftMath.js';

const NOW = Date.parse('2026-12-18T20:00:00Z');
const inMs = (ms) => new Date(NOW + ms).toISOString();

test('the clock shows hours only when there are any, and stops at zero', () => {
  expect([59, 60, 605, 3600, 86_399, -4].map(clockText)).toEqual(['0:59', '1:00', '10:05', '1:00:00', '23:59:59', '0:00']);
});

describe('how often the board is loaded', () => {
  const drafting = (patch) => ({ status: 'DRAFTING', myNextOverall: 14, picksUntilMyTurn: 6, ...patch });

  test('faster when the turn is close, slower when hidden, and never for a hidden spectator', () => {
    expect(pollDelay(drafting(), false, NOW)).toBe(4000);
    expect(pollDelay(drafting({ picksUntilMyTurn: 2 }), false, NOW)).toBe(2000);
    expect(pollDelay(drafting(), true, NOW)).toBe(10_000);
    expect(pollDelay(drafting({ myNextOverall: null, picksUntilMyTurn: null }), false, NOW)).toBe(4000);
    expect(pollDelay(drafting({ myNextOverall: null, picksUntilMyTurn: null }), true, NOW)).toBeNull();
    expect(pollDelay({ status: 'PRESEASON' }, false, NOW)).toBeNull();
    expect(pollDelay(null, false, NOW)).toBeNull();
  });

  test('the lobby looks again the moment the draft is due', () => {
    const lobby = (until, myTeamId = 1) => ({ status: 'REGISTRATION', myTeamId, draftAt: until == null ? null : inMs(until) });
    expect(pollDelay(lobby(null), false, NOW)).toBe(20_000);
    expect(pollDelay(lobby(5000), false, NOW)).toBe(6000);
    expect(pollDelay(lobby(3_600_000), false, NOW)).toBe(20_000);
    expect(pollDelay(lobby(-1000), false, NOW)).toBe(3000);
    expect(pollDelay(lobby(-600_000), false, NOW)).toBe(20_000);
    expect(pollDelay(lobby(3_600_000), true, NOW)).toBe(3_601_000);
    expect(pollDelay(lobby(3_600_000, null), true, NOW)).toBeNull();
    expect(pollDelay(lobby(null), true, NOW)).toBeNull();
  });
});

test('says when your next pick is', () => {
  expect(nextPickText({ myNextOverall: 14, picksUntilMyTurn: 3 })).toBe('Your next pick: #14 (in 3 picks)');
  expect(nextPickText({ myNextOverall: 14, picksUntilMyTurn: 1 })).toBe('Your next pick: #14 (up next)');
  expect(nextPickText({ myNextOverall: null, picksUntilMyTurn: null })).toBeNull();
});

test('moves a ticker, and leaves the list alone at either end', () => {
  const list = ['A', 'B', 'C'];
  expect(moved(list, 'C', -1)).toEqual(['A', 'C', 'B']);
  expect(moved(list, 'A', 1)).toEqual(['B', 'A', 'C']);
  expect(moved(list, 'A', -1)).toBe(list);
  expect(moved(list, 'C', 1)).toBe(list);
  expect(moved(list, 'Z', 1)).toBe(list);
});

test('stocks without a price sort last either way', () => {
  const stocks = [
    { ticker: 'B', name: 'Beta', lastClose: null },
    { ticker: 'C', name: 'Alpha', lastClose: 5, month: 1 },
    { ticker: 'A', name: 'Gamma', lastClose: 9, month: 4 },
    { ticker: 'D', name: 'Delta', lastClose: null },
  ];
  const order = (sort) => sortStocks(stocks, sort).map((s) => s.ticker).join('');
  expect(order('ticker')).toBe('ABCD');
  expect(order('name')).toBe('CBDA');
  expect(order('closeHigh')).toBe('ACBD');
  expect(order('closeLow')).toBe('CABD');
  expect(order('month')).toBe('ACBD');
  expect(stocks.filter((s) => matches(s, ' gam ')).map((s) => s.ticker)).toEqual(['A']);
});
