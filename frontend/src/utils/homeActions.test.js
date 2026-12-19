import { describe, expect, it } from 'vitest';
import { actionItems, checklistSteps, monthWord } from './homeActions.js';

const NOW = new Date('2027-01-28T12:00:00Z').getTime();
const summary = (changes = {}) => ({
  id: 3,
  status: 'IN_SEASON',
  firstMonth: '2026-12',
  monthLabels: ['Dec 2026', 'Jan 2027', 'Feb 2027'],
  finalizedMonths: 0,
  myTeam: { id: 1 },
  canManage: false,
  draftAt: null,
  ...changes,
});
const ids = (options) => actionItems({ now: NOW, ...options }).map((item) => item.id);

it('names a season month, across the new year', () => {
  expect(monthWord(summary(), 0)).toBe('December');
  expect(monthWord(summary(), 2)).toBe('February');
});

describe('what is waiting for you', () => {
  it('puts your pick first', () => {
    const [pick] = actionItems({
      summary: summary({ status: 'DRAFTING' }),
      overview: { myTurn: true, onTheClockUntil: null, pendingRequests: 0, callsMonth: null },
      now: NOW,
    });
    expect(pick).toMatchObject({ id: 'pick', text: 'It’s your pick!', to: '/leagues/3/draft', urgent: true });
  });

  it('counts down to the lock, and calms down once the calls are in', () => {
    const overview = { callsMonth: 2, callsSubmitted: false, pendingRequests: 0 };
    const locksAt = new Date(NOW + (2 * 24 + 4) * 3_600_000).toISOString();
    const [calls] = actionItems({ summary: summary(), overview, locksAt, now: NOW });
    expect(calls).toMatchObject({ text: 'Set your February calls', detail: 'Locks in 2d 4h', urgent: true });
    const [sent] = actionItems({ summary: summary(), overview: { ...overview, callsSubmitted: true }, locksAt, now: NOW });
    expect(sent.text).toBe('Your February calls are in');
    expect(sent.urgent).toBeUndefined();
  });

  it('lists requests and offers before anything that can wait', () => {
    expect(
      ids({
        summary: summary({ canManage: true, status: 'REGISTRATION' }),
        overview: { pendingRequests: 2, callsMonth: null },
        pendingTrades: 1,
      }),
    ).toEqual(['requests', 'trades', 'draft']);
  });

  it('has nothing for a visitor', () => {
    expect(ids({ summary: summary({ myTeam: null }), overview: null })).toEqual([]);
  });
});

describe('getting started', () => {
  const overview = (callsSubmitted) => ({ callsMonth: 0, callsSubmitted });
  const done = (options) => checklistSteps(options).map((step) => step.done);

  it('ticks off what has been done', () => {
    expect(done({ summary: summary({ status: 'REGISTRATION' }), overview: null, sawStandings: true })).toEqual([true, false, false, false]);
    expect(done({ summary: summary({ status: 'PRESEASON' }), overview: overview(true), sawStandings: false })).toEqual([true, true, true, false]);
  });

  it('goes away when complete, after the first month, and for visitors', () => {
    expect(checklistSteps({ summary: summary({ status: 'PRESEASON' }), overview: overview(true), sawStandings: true })).toBeNull();
    expect(checklistSteps({ summary: summary({ finalizedMonths: 1 }), overview: null, sawStandings: false })).toBeNull();
    expect(checklistSteps({ summary: summary({ status: 'COMPLETE' }), overview: null, sawStandings: false })).toBeNull();
    expect(checklistSteps({ summary: summary({ myTeam: null }), overview: null, sawStandings: false })).toBeNull();
  });
});
