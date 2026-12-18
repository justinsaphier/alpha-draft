import { describe, expect, it } from 'vitest';
import { defaultCallsMonth, headToHead, monthFromParam, monthItems, perfectCalls, scoreCalls, scoreSheet } from './calls.js';

const labels = ['Jan 2027', 'Feb 2027', 'Mar 2027'];

describe('months', () => {
  it('opens on the month whose calls can be set', () => {
    expect(defaultCallsMonth({ status: 'PRESEASON', currentMonth: -1, monthLabels: labels })).toBe(0);
    expect(defaultCallsMonth({ status: 'IN_SEASON', currentMonth: 0, monthLabels: labels })).toBe(1);
    expect(defaultCallsMonth({ status: 'IN_SEASON', currentMonth: 2, monthLabels: labels })).toBe(2);
    expect(defaultCallsMonth({ status: 'COMPLETE', currentMonth: 2, monthLabels: labels })).toBe(2);
  });

  it('reads ?month= as a season month, and nothing else', () => {
    expect(monthFromParam('1', 3)).toBe(0);
    expect(monthFromParam('3', 3)).toBe(2);
    for (const bad of [null, '', '0', '4', '-1', 'x', '1.5']) expect(monthFromParam(bad, 3)).toBeNull();
  });

  it('labels each month with its points, live, open or later', () => {
    const items = monthItems({ status: 'IN_SEASON', currentMonth: 1, monthLabels: [...labels, 'Apr 2027'] }, { monthly: [4.25] });
    expect(items.map((item) => item.note)).toEqual(['+4.3', 'Live', 'Open', 'Later']);
  });
});

describe('scoreSheet', () => {
  const picks = [
    { ticker: 'A', direction: 'LONG', levered: true, startPrice: 100, price: 110, endPrice: 105 },
    { ticker: 'B', direction: null, levered: false, startPrice: 100, price: 150, endPrice: 150 },
    { ticker: 'C', direction: 'SHORT', levered: false, startPrice: null, price: 90, endPrice: null },
  ];

  it('ticks with live quotes while the month is live', () => {
    expect(scoreSheet({ finished: false, picks }).total).toBeCloseTo(20);
    expect(scoreSheet({ finished: false, picks }, { A: { price: 120, live: true } }).total).toBeCloseTo(40);
  });

  it('keeps the closing prices of a finished month, and leaves out what cannot be scored', () => {
    const { rows, total } = scoreSheet({ finished: true, picks }, { A: { price: 999 } });
    expect(total).toBeCloseTo(10);
    expect(rows[1]).toMatchObject({ points: null });
    expect(rows[1].returnPct).toBeCloseTo(50);
    expect(rows[2]).toMatchObject({ returnPct: null, points: null });
    expect(scoreSheet(null)).toEqual({ rows: [], total: 0 });
  });
});

describe('what-if', () => {
  const picks = [
    { ticker: 'A', direction: 'LONG', returnPct: 5, startPrice: 100, endPrice: 105 },
    { ticker: 'B', direction: 'LONG', returnPct: -8, startPrice: 100, endPrice: 92 },
    { ticker: 'C', direction: 'LONG', returnPct: null, startPrice: null, endPrice: null },
  ];

  it('finds the perfect calls and scores them', () => {
    const best = perfectCalls(picks);
    expect(best).toEqual({ directions: { A: 'LONG', B: 'SHORT', C: 'LONG' }, levered: 'B' });
    expect(scoreCalls(picks, best.directions, best.levered).total).toBeCloseTo(21);
  });
});

it('counts the months each team won', () => {
  expect(headToHead({ monthly: [1, 2, 3, -1] }, { monthly: [0, 2, 5, -3] })).toEqual({ wins: 2, losses: 1, ties: 1, played: 4 });
  expect(headToHead({ monthly: [] }, { monthly: [] }).played).toBe(0);
});
