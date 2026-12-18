import { describe, expect, test } from 'vitest';
import { changeOver, formatReturn, timeAgo, toneOf, withLivePoint } from './stockMath.js';

const CLOSES = [
  { date: '2026-12-16', close: 100 },
  { date: '2026-12-17', close: '104.5' },
];

test('returns carry a sign, and a missing one is a dash', () => {
  expect(formatReturn(6.23)).toBe('+6.2%');
  expect(formatReturn(-0.5, 2)).toBe('-0.50%');
  expect(formatReturn(null)).toBe('—');
  expect([toneOf(1), toneOf(-1), toneOf(0), toneOf(null)]).toEqual(['pos', 'neg', '', '']);
});

describe('withLivePoint', () => {
  test('adds today at the live price, by the New York date', () => {
    // 1 AM UTC on the 19th is still the evening of the 18th in New York.
    const quote = { price: 110, at: Date.parse('2026-12-19T01:00:00Z'), live: true };
    expect(withLivePoint(CLOSES, quote)).toEqual([
      { time: '2026-12-16', value: 100 },
      { time: '2026-12-17', value: 104.5 },
      { time: '2026-12-18', value: 110 },
    ]);
  });

  test('keeps the stored close of a day once there is one, and ignores a price that is not live', () => {
    expect(withLivePoint(CLOSES, { price: 110, at: Date.parse('2026-12-17T22:00:00Z'), live: true })).toHaveLength(2);
    expect(withLivePoint(CLOSES, { price: 110, at: Date.parse('2026-12-18T15:00:00Z'), live: false })).toHaveLength(2);
    expect(withLivePoint(CLOSES, undefined)).toHaveLength(2);
    expect(withLivePoint([], { price: 1, at: 1, live: true })).toEqual([]);
  });
});

test('the change over a chart needs two points', () => {
  expect(changeOver(withLivePoint(CLOSES))).toBeCloseTo(4.5);
  expect(changeOver([{ time: 'x', value: 5 }])).toBeNull();
});

test('headline times read like a person would say them', () => {
  const now = Date.parse('2026-12-18T15:00:00Z');
  expect(timeAgo('2026-12-18T14:59:50Z', now)).toBe('just now');
  expect(timeAgo('2026-12-18T14:20:00Z', now)).toBe('40 min ago');
  expect(timeAgo('2026-12-18T12:00:00Z', now)).toBe('3 h ago');
  expect(timeAgo('2026-12-17T12:00:00Z', now)).toBe('1 day ago');
  expect(timeAgo('2026-11-01T12:00:00Z', now)).toBe('Nov 1');
  expect(timeAgo('nonsense', now)).toBe('');
});
