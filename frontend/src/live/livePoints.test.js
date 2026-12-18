import { expect, test } from 'vitest';
import { livePoints } from './livePoints.js';

// Expected numbers were computed in Java with the backend's own arithmetic
// (SeasonService.liveBreakdown and Scoring.points) on BigDecimal prices, as the server does.
const ROWS = [
  { ticker: 'AAPL', direction: 'LONG', levered: false, startPrice: 230.5, livePrice: 229 },
  { ticker: 'NVDA', direction: 'SHORT', levered: true, startPrice: 181, livePrice: 180 },
  { ticker: 'XOM', direction: 'LONG', levered: true, startPrice: 99.99, livePrice: null },
  { ticker: 'BRK.B', direction: 'SHORT', levered: false, startPrice: 512.25, livePrice: 515 },
  { ticker: 'TSLA', direction: 'LONG', levered: false, startPrice: null, livePrice: 300 },
  { ticker: 'AMD', direction: 'LONG', levered: false, startPrice: 0, livePrice: 150 },
  { ticker: 'MSFT', direction: 'LONG', levered: true, startPrice: 480, livePrice: null },
];

// Prices as the live stream sends them (4 decimals).
const QUOTES = {
  AAPL: { ticker: 'AAPL', price: 232.1, live: true },
  NVDA: { ticker: 'NVDA', price: 176.42, live: true },
  XOM: { ticker: 'XOM', price: 101.2345, live: true },
};

test('scores each call exactly as the backend does, to the last digit', () => {
  const { rows, total } = livePoints(ROWS, QUOTES);

  expect(rows.map((row) => [row.ticker, row.livePrice, row.returnPct, row.points])).toEqual([
    ['AAPL', 232.1, 0.694143167028205, 0.694143167028205],
    ['NVDA', 176.42, -2.530386740331503, 5.060773480663006],
    ['XOM', 101.2345, 1.2446244624462421, 2.4892489248924843],
    ['BRK.B', 515, 0.5368472425573367, -0.5368472425573367],
    ['TSLA', 300, 0, 0],
    ['AMD', 150, 0, 0],
    ['MSFT', null, 0, 0],
  ]);
  expect(total).toBe(7.707318330026358);
});

test('a row without a quote keeps the server\'s price and is not marked live', () => {
  const { rows } = livePoints(ROWS, QUOTES);

  expect(rows[0]).toMatchObject({ ticker: 'AAPL', livePrice: 232.1, live: true });
  expect(rows[3]).toMatchObject({ ticker: 'BRK.B', livePrice: 515, live: false });
  expect(rows[3].direction).toBe('SHORT'); // the row's own fields are kept
});

test('prices may arrive as strings, and no rows score nothing', () => {
  const { rows } = livePoints([{ ticker: 'AAPL', direction: 'LONG', levered: false, startPrice: '230.5000' }], {
    AAPL: { price: '232.1000', live: true },
  });
  expect(rows[0].points).toBe(0.694143167028205);

  expect(livePoints([], QUOTES)).toEqual({ rows: [], total: 0 });
  expect(livePoints(undefined)).toEqual({ rows: [], total: 0 });
});
