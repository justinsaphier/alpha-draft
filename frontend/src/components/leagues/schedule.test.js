import { describe, expect, it } from 'vitest';
import { inviteCodeFrom, monthName, pickTimerLabel, scheduleErrors, seasonSpan, timeUntil, upcomingMonths } from './schedule.js';

describe('schedule', () => {
  it('starts the month list with next month and keeps a saved one', () => {
    expect(upcomingMonths(new Date(2026, 11, 31), 2)).toEqual(['2027-01', '2027-02']);
    expect(upcomingMonths(new Date(2026, 11, 31), 2, '2026-12')).toEqual(['2026-12', '2027-01', '2027-02']);
  });

  it('names months and seasons that cross a year', () => {
    expect(monthName('2027-01')).toBe('January 2027');
    expect(monthName(null)).toBe('');
    expect(seasonSpan('2026-11', 3)).toBe('November 2026 to January 2027');
    expect(seasonSpan('2026-11', 1)).toBe('November 2026');
  });

  it('counts down in the two biggest units', () => {
    const now = Date.parse('2027-01-01T00:00:00Z');
    expect(timeUntil('2027-01-03T04:10:00Z', now)).toBe('2d 4h');
    expect(timeUntil('2027-01-01T03:10:00Z', now)).toBe('3h 10m');
    expect(timeUntil('2027-01-01T00:00:30Z', now)).toBe('under a minute');
  });

  it('writes pick timers in words', () => {
    expect([30, 60, 90, 300].map(pickTimerLabel)).toEqual(['30 seconds', '1 minute', '90 seconds', '5 minutes']);
  });

  it('wants a future draft time only when one is being set', () => {
    expect(scheduleErrors({ scheduleDraft: false, draftAt: '' })).toEqual({});
    expect(scheduleErrors({ scheduleDraft: true, draftAt: '' }).draftAt).toMatch(/Choose a date/);
    expect(scheduleErrors({ scheduleDraft: true, draftAt: '2020-01-01T10:00' }).draftAt).toMatch(/future/);
  });

  it('finds the invite code in a link or on its own', () => {
    expect(inviteCodeFrom(' https://example.com/join/ABCD2345?x=1 ')).toBe('ABCD2345');
    expect(inviteCodeFrom('abcd-2345')).toBe('ABCD2345');
    expect(inviteCodeFrom('  ')).toBe('');
  });
});
