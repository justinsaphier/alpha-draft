import { expect, it } from 'vitest';
import { eventLink, mergeEvents, unseenEvents } from './activity.js';

const event = (id, changes = {}) => ({ id, leagueId: 3, type: 'PICK', at: '2027-01-10T12:00:00Z', mine: false, ...changes });

it('sends each kind of event to its page', () => {
  expect(eventLink(event(1))).toBe('/leagues/3/draft');
  expect(eventLink(event(1, { type: 'SCORE', month: 0 }))).toBe('/leagues/3/recap/1');
  expect(eventLink(event(1, { type: 'TRADE' }))).toBe('/leagues/3/transactions');
  expect(eventLink(event(1, { type: 'SOMETHING_NEW' }))).toBe('/leagues/3');
});

it('adds new events on top without repeats', () => {
  expect(mergeEvents([event(5), event(4)], [event(4), event(3)]).map((e) => e.id)).toEqual([5, 4, 3]);
});

it('counts news since you last looked, never your own', () => {
  const now = new Date('2027-01-10T13:00:00Z').getTime();
  const old = event(1, { leagueId: 4, at: '2027-01-01T12:00:00Z' });
  const events = [event(3), event(2, { mine: true }), old];
  expect(unseenEvents(events, {}, now).map((e) => e.id)).toEqual([3]);
  expect(unseenEvents(events, { 3: new Date('2027-01-10T12:00:00Z').getTime() }, now)).toEqual([]);
});
