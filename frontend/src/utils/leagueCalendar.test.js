import { describe, expect, it } from 'vitest';
import { calendarFileName, foldLine, leagueCalendar, leagueDates } from './leagueCalendar.js';

const NAME = 'Wall Street Bets, Semicolons; and Commas — Test League';
const league = (changes = {}) => ({
  id: 7,
  name: NAME,
  status: 'REGISTRATION',
  draftAt: '2027-01-24T23:00:00Z',
  firstMonth: '2027-02',
  seasonMonths: 12,
  ...changes,
});
const now = new Date('2026-12-18T00:00:00Z');
const build = (changes, options = {}) =>
  leagueCalendar({ league: league(changes), origin: 'https://alpha-draft.example', now, ...options });
const unfold = (ics) => ics.replace(/\r\n /g, '');
const bytes = (text) => new TextEncoder().encode(text).length;
const count = (text, pattern) => (text.match(pattern) ?? []).length;

describe('leagueCalendar', () => {
  const ics = build();

  it('follows the calendar format: line endings, line length and balanced blocks', () => {
    expect(ics.startsWith('BEGIN:VCALENDAR\r\nVERSION:2.0\r\n')).toBe(true);
    expect(ics.endsWith('END:VCALENDAR\r\n')).toBe(true);
    expect(/[^\r]\n/.test(ics)).toBe(false);
    expect(ics.split('\r\n').every((line) => bytes(line) <= 75)).toBe(true);
    expect(count(ics, /^BEGIN:/gm)).toBe(count(ics, /^END:/gm));
    for (const event of unfold(ics).split('BEGIN:VEVENT').slice(1)) {
      expect(event).toMatch(/UID:/);
      expect(event).toMatch(/DTSTAMP:20261218T000000Z/);
      expect(event).toMatch(/DTSTART/);
    }
  });

  it('escapes the league name and folds it without breaking it', () => {
    expect(unfold(ics)).toContain('Wall Street Bets\\, Semicolons\\; and Commas — Test League');
    const long = `SUMMARY:${'—é😀'.repeat(40)}`;
    expect(foldLine(long).split('\r\n').every((line) => bytes(line) <= 75)).toBe(true);
    expect(unfold(foldLine(long))).toBe(long);
  });

  it('has the draft, every month’s calls and every scoring day, with steady ids', () => {
    expect(count(ics, /BEGIN:VEVENT/g)).toBe(25);
    const ids = unfold(ics).match(/^UID:.*$/gm);
    expect(new Set(ids).size).toBe(25);
    expect(ids).toContain('UID:league-7-calls-12@alphadraft');
    expect(unfold(ics)).toContain('DTSTART:20270124T230000Z');
    expect(unfold(ics)).toContain('set your January 2028 calls');
  });

  it('puts calls on the last day before the month and scoring on the day after it', () => {
    const february = leagueDates({ league: league(), now }).find((date) => date.id === 'calls-1');
    expect(february.start.toISOString()).toBe('2027-01-31T00:00:00.000Z');
    expect(unfold(ics)).toContain('DTSTART;VALUE=DATE:20270131\r\nDTEND;VALUE=DATE:20270201');
    expect(unfold(ics)).toContain('UID:league-7-scored-1@alphadraft\r\nDTSTAMP:20261218T000000Z\r\nDTSTART;VALUE=DATE:20270301');
  });

  it('leaves out what is over', () => {
    const later = leagueDates({ league: league({ status: 'IN_SEASON' }), now: new Date('2027-12-15T12:00:00Z') });
    expect(later.map((date) => date.id)).toEqual(['calls-12', 'scored-11', 'scored-12']);
    expect(leagueDates({ league: league({ status: 'COMPLETE' }), now })).toEqual([]);
    expect(leagueDates({ league: null, now })).toEqual([]);
    expect(leagueDates({ league: league({ draftAt: null, firstMonth: null }), now })).toEqual([]);
  });

  it('can hold only some kinds of dates', () => {
    expect(leagueDates({ league: league(), events: ['draft'], now }).map((date) => date.id)).toEqual(['draft']);
    expect(leagueDates({ league: league({ seasonMonths: 2 }), events: ['calls'], now })).toHaveLength(2);
  });

  it('names the file after the league', () => {
    expect(calendarFileName('Tulane Trading Club!')).toBe('alpha-draft-tulane-trading-club.ics');
    expect(calendarFileName('***')).toBe('alpha-draft-league.ics');
  });
});
