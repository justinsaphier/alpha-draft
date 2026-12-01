import { expect, test } from 'vitest';
import { pickLeague } from './useLeagues.js';

const leagues = [
  { id: 1, name: 'Open', myStatus: null },
  { id: 2, name: 'Mine', myStatus: 'ACCEPTED' },
  { id: 3, name: 'Other', myStatus: 'PENDING' },
];

test('keeps the remembered league when it still exists', () => {
  expect(pickLeague(leagues, 3)).toBe(3);
});

test('falls back to a league the player is in', () => {
  expect(pickLeague(leagues, 99)).toBe(2);
});

test('falls back to the first league when the player is in none', () => {
  expect(pickLeague([{ id: 5, myStatus: null }, { id: 6, myStatus: null }], null)).toBe(5);
});

test('there is nothing to pick without leagues', () => {
  expect(pickLeague([], 1)).toBeNull();
});
