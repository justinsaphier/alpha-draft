// A league's dates as a calendar file (.ics, RFC 5545), built in the browser: draft day, the last day
// to set each month's calls, and the day each month is scored.

const CRLF = '\r\n';
const MAX_OCTETS = 75;
const HOUR = 3600_000;
const encoder = new TextEncoder();

// What can go in the file. Pass some of these as `events` to leave the others out.
export const CALENDAR_EVENTS = ['draft', 'calls', 'scored'];

// Backslashes, semicolons, commas and line breaks have a meaning in calendar text.
const escapeText = (value) =>
  String(value).replace(/\\/g, '\\\\').replace(/;/g, '\\;').replace(/,/g, '\\,').replace(/\r?\n/g, '\\n');

// Lines over 75 bytes go on in the next line after a space. Counted in UTF-8 bytes, and never split
// inside a character.
export function foldLine(line) {
  const out = [];
  let current = '';
  let limit = MAX_OCTETS;
  for (const char of line) {
    if (encoder.encode(current + char).length > limit) {
      out.push(current);
      current = char;
      limit = MAX_OCTETS - 1; // the next line starts with a space
    } else {
      current += char;
    }
  }
  out.push(current);
  return out.join(`${CRLF} `);
}

const asInstant = (date) => date.toISOString().replace(/[-:]/g, '').replace(/\.\d{3}/, '');
const asDay = (date) => date.toISOString().slice(0, 10).replace(/-/g, '');
const addDays = (date, days) => new Date(date.getTime() + days * 24 * HOUR);
const MONTH = new Intl.DateTimeFormat('en-US', { month: 'long', year: 'numeric', timeZone: 'UTC' });

// The dates still to come, soonest first: { id, title, details, url, start, end, allDay, alarm }.
// All-day events run from midnight to midnight and carry no time zone, so they land on the right day
// anywhere. league is a league card: { id, name, status, draftAt, firstMonth, seasonMonths }.
export function leagueDates({ league, events = CALENDAR_EVENTS, origin = '', now = new Date() }) {
  if (!league || league.status === 'COMPLETE') return [];
  const base = `${origin}/leagues/${league.id}`;
  const dates = [];
  const beforeDraft = !league.status || league.status === 'REGISTRATION';
  if (events.includes('draft') && beforeDraft && league.draftAt) {
    const start = new Date(league.draftAt);
    dates.push({
      id: 'draft',
      title: `${league.name}: draft day`,
      details: 'Six rounds in snake order. Open the draft room a few minutes early.',
      url: `${base}/draft`,
      start,
      end: new Date(start.getTime() + HOUR),
      allDay: false,
      alarm: { trigger: '-PT15M', text: 'The draft starts in 15 minutes' },
    });
  }
  const first = /^(\d{4})-(\d{2})$/.exec(league.firstMonth ?? '');
  for (let i = 0; first && i < (league.seasonMonths ?? 0); i += 1) {
    const starts = new Date(Date.UTC(Number(first[1]), Number(first[2]) - 1 + i, 1));
    const ends = new Date(Date.UTC(Number(first[1]), Number(first[2]) + i, 1));
    const month = MONTH.format(starts);
    if (events.includes('calls')) {
      dates.push({
        id: `calls-${i + 1}`,
        title: `${league.name}: set your ${month} calls`,
        details: `Last day to call your stocks long or short and pick your 2x. Calls lock when ${month} starts.`,
        url: `${base}/calls?month=${i + 1}`,
        start: addDays(starts, -1),
        end: starts,
        allDay: true,
        // Nine in the morning of the day itself.
        alarm: { trigger: 'PT9H', text: `Your ${month} calls lock tonight` },
      });
    }
    if (events.includes('scored')) {
      dates.push({
        id: `scored-${i + 1}`,
        title: `${league.name}: ${month} is scored`,
        details: 'The month closes in the evening, once the last closing prices are in. Then the recap is out.',
        url: `${base}/recap/${i + 1}`,
        start: ends,
        end: addDays(ends, 1),
        allDay: true,
        alarm: null,
      });
    }
  }
  return dates.filter((date) => date.end > now).sort((a, b) => a.start - b.start);
}

// The file itself. The same event keeps the same UID, so adding the file again updates the calendar
// instead of doubling every entry.
export function leagueCalendar({ league, events, origin = '', now = new Date() }) {
  const lines = [
    'BEGIN:VCALENDAR',
    'VERSION:2.0',
    'PRODID:-//Alpha Draft//League calendar//EN',
    'CALSCALE:GREGORIAN',
    'METHOD:PUBLISH',
    `X-WR-CALNAME:${escapeText(league.name)} (Alpha Draft)`,
  ];
  for (const date of leagueDates({ league, events, origin, now })) {
    lines.push(
      'BEGIN:VEVENT',
      `UID:league-${league.id}-${date.id}@alphadraft`,
      `DTSTAMP:${asInstant(now)}`,
      date.allDay ? `DTSTART;VALUE=DATE:${asDay(date.start)}` : `DTSTART:${asInstant(date.start)}`,
      date.allDay ? `DTEND;VALUE=DATE:${asDay(date.end)}` : `DTEND:${asInstant(date.end)}`,
      `SUMMARY:${escapeText(date.title)}`,
      `DESCRIPTION:${escapeText(`${date.details}\n${date.url}`)}`,
      `URL:${date.url}`,
    );
    // A whole day should not show the player as busy.
    if (date.allDay) lines.push('TRANSP:TRANSPARENT');
    if (date.alarm) {
      lines.push(
        'BEGIN:VALARM',
        'ACTION:DISPLAY',
        `DESCRIPTION:${escapeText(date.alarm.text)}`,
        `TRIGGER:${date.alarm.trigger}`,
        'END:VALARM',
      );
    }
    lines.push('END:VEVENT');
  }
  lines.push('END:VCALENDAR');
  return lines.map(foldLine).join(CRLF) + CRLF;
}

// "Tulane Trading Club" -> "alpha-draft-tulane-trading-club.ics"
export function calendarFileName(name) {
  const slug = String(name ?? '').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '').slice(0, 40);
  return `alpha-draft-${slug || 'league'}.ics`;
}
