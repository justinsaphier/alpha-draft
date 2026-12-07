import { barWidth, fillDays, seasonSeries } from './chartData.js';

const months = ['Oct 2026', 'Nov 2026', 'Dec 2026', 'Jan 2027'];
const standings = [
  { teamId: 1, monthly: [4, 2.5], live: 1.25 },
  { teamId: 2, monthly: [-1, 3], live: -0.5 },
];

test('each team runs from 0 at the season start through every finished month to today', () => {
  const series = seasonSeries(standings, months, new Date(2026, 11, 7));
  expect(series[1]).toEqual([
    { time: '2026-10-01', value: 0 },
    { time: '2026-10-31', value: 4 },
    { time: '2026-11-30', value: 6.5 },
    { time: '2026-12-07', value: 7.75 },
  ]);
  expect(series[2].map((p) => p.value)).toEqual([0, -1, 2, 1.5]);
});

test('no live point before the season, and nothing without teams or a readable first month', () => {
  const preseason = [{ teamId: 1, monthly: [], live: null }];
  expect(seasonSeries(preseason, months, new Date(2026, 8, 20))).toEqual({ 1: [{ time: '2026-10-01', value: 0 }] });
  expect(seasonSeries([], months)).toEqual({});
  expect(seasonSeries(standings, ['Someday'])).toEqual({});
});

test('bar widths are scaled so the largest value fills half the track', () => {
  expect(barWidth(10, [10, -5, 2])).toBe(50);
  expect(barWidth(-5, [10, -5, 2])).toBe(25);
  expect(barWidth(3, [0, 0])).toBe(0);
});

test('fills one point per day on a straight line between the given points', () => {
  const daily = fillDays([
    { time: '2026-10-30', value: 0 },
    { time: '2026-11-02', value: 3 },
    { time: '2026-11-03', value: 1 },
  ]);
  expect(daily).toEqual([
    { time: '2026-10-30', value: 0 },
    { time: '2026-10-31', value: 1 },
    { time: '2026-11-01', value: 2 },
    { time: '2026-11-02', value: 3 },
    { time: '2026-11-03', value: 1 },
  ]);
  expect(fillDays([{ time: '2026-10-01', value: 0 }])).toHaveLength(1);
});
