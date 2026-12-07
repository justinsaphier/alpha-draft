import { cumulativeSeries, pointsByHolding, totalsByTeam } from './chartData.js';

const months = ['Dec 2026', 'Jan 2027', 'Feb 2027'];
const standings = [
  { teamId: 1, name: 'Bulls', color: '#0f0', monthly: [4, 2.5, null], live: 1.25, total: 6.5 },
  { teamId: 2, name: 'Bears', color: '#f00', monthly: [-1, 3, null], live: -0.5, total: 2 },
];

test('running totals start at zero, add each finished month, and end with the live month', () => {
  expect(cumulativeSeries(standings, months)).toEqual([
    { label: 'Start', 1: 0, 2: 0 },
    { label: 'Dec 2026', 1: 4, 2: -1 },
    { label: 'Jan 2027', 1: 6.5, 2: 2 },
    { label: 'Live', 1: 7.75, 2: 1.5 },
  ]);
});

test('no live row before the season, and nothing at all without teams', () => {
  const preseason = standings.map((row) => ({ ...row, monthly: [null, null, null], live: null }));
  expect(cumulativeSeries(preseason, months)).toEqual([{ label: 'Start', 1: 0, 2: 0 }]);
  expect(cumulativeSeries([], months)).toEqual([]);
  expect(cumulativeSeries(undefined, months)).toEqual([]);
});

test('team totals include live points and are sorted best first', () => {
  expect(totalsByTeam([standings[1], standings[0]])).toEqual([
    { teamId: 1, name: 'Bulls', color: '#0f0', points: 7.75 },
    { teamId: 2, name: 'Bears', color: '#f00', points: 1.5 },
  ]);
  expect(totalsByTeam(null)).toEqual([]);
});

test('holdings are sorted by points and keep the 2x flag', () => {
  const live = [
    { ticker: 'XOM', points: -1.234, levered: false },
    { ticker: 'NVDA', points: 6.5, levered: true },
  ];
  expect(pointsByHolding(live)).toEqual([
    { ticker: 'NVDA', points: 6.5, levered: true },
    { ticker: 'XOM', points: -1.23, levered: false },
  ]);
});
