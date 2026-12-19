import { describe, expect, it } from 'vitest';
import { nextStep, ordinal, sortMyLeagues } from './nextStep.js';

const NOW = Date.parse('2026-12-18T12:00:00Z');
const league = (over) => ({ id: 3, status: 'IN_SEASON', leagueSize: 8, acceptedCount: 5, myStatus: 'ACCEPTED', champion: null, ...over });

describe('nextStep', () => {
  it('counts down to a scheduled draft', () => {
    const step = nextStep(league({ status: 'REGISTRATION', draftAt: '2026-12-20T16:00:00Z' }), null, NOW);
    expect(step).toMatchObject({ text: 'Draft starts in 2d 4h', detail: '3 seats open', to: '/leagues/3/draft', urgent: false });
  });

  it('puts join requests first for whoever answers them', () => {
    const step = nextStep(league({ status: 'REGISTRATION', isCommissioner: true }), { pendingRequests: 2 }, NOW);
    expect(step).toMatchObject({ text: '2 players want to join', to: '/leagues/3/settings?section=players', urgent: true });
  });

  it('says when it is your pick, and otherwise who is on the clock', () => {
    const drafting = league({ status: 'DRAFTING' });
    expect(nextStep(drafting, { myTurn: true }, NOW)).toMatchObject({ text: 'It’s your pick!', urgent: true });
    expect(nextStep(drafting, { myTurn: false, onTheClock: 'Bull Run' }, NOW).detail).toBe('Bull Run is on the clock');
  });

  it('asks for calls that are owed, then shows your rank', () => {
    const owed = { callsMonth: 1, callsLabel: 'Jan 2027', callsSubmitted: false, callsDueBy: '2026-12-31', rank: 3, teamCount: 8 };
    expect(nextStep(league(), owed, NOW)).toMatchObject({
      text: 'Set your January calls',
      detail: 'Due by Dec 31 · Ranked 3rd of 8',
      to: '/leagues/3/calls',
      urgent: true,
    });
    expect(nextStep(league(), { ...owed, callsSubmitted: true }, NOW).text).toBe('Ranked 3rd of 8');
  });

  it('names the champion of a finished season', () => {
    const step = nextStep(league({ status: 'COMPLETE', champion: 'Bull Run' }), { rank: 2, teamCount: 6 }, NOW);
    expect(step).toMatchObject({ text: 'Champion: Bull Run', detail: 'You finished 2nd of 6' });
  });

  it('still answers when the overview could not be loaded', () => {
    for (const status of ['REGISTRATION', 'DRAFTING', 'PRESEASON', 'IN_SEASON', 'COMPLETE']) {
      expect(nextStep(league({ status }), undefined, NOW).text).not.toBe('');
    }
  });
});

it('writes ordinals', () => {
  expect([1, 2, 3, 4, 11, 12, 21].map(ordinal)).toEqual(['1st', '2nd', '3rd', '4th', '11th', '12th', '21st']);
});

it('sorts leagues waiting on you first and finished ones last', () => {
  const rows = [
    league({ id: 1, status: 'COMPLETE' }),
    league({ id: 2, status: 'REGISTRATION', myStatus: 'PENDING' }),
    league({ id: 3 }),
    league({ id: 4, status: 'DRAFTING' }),
  ];
  const sorted = sortMyLeagues(rows, new Map([[4, { myTurn: true }]]), NOW);
  expect(sorted.map(({ id }) => id)).toEqual([4, 3, 2, 1]);
});
