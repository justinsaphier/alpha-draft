// Spike: "Add to calendar" for a league, built entirely in the browser (no backend, no account,
// no new data). Research only, not app code.
//
// Events: draft day (1 h, from league.draftAt), and for each season month an all-day "set your
// calls" reminder on the last day before the month locks, plus "month scored" the day after it
// ends. Month boundaries follow SeasonService.finalizeIfDue: a month closes (and the next locks)
// at the first check after the calendar month ends, so the exact minute isn't fixed; all-day
// events say "by end of day" instead of promising a time.
//
// Run: node docs/research/spikes/league-calendar.mjs   (writes nothing; prints the .ics and checks)

const CRLF = '\r\n';

// RFC 5545 3.3.11: escape backslash, semicolon, comma and newlines in TEXT values.
const text = (s) => String(s).replace(/\\/g, '\\\\').replace(/;/g, '\\;').replace(/,/g, '\\,').replace(/\r?\n/g, '\\n');

// RFC 5545 3.1: lines longer than 75 octets are folded with CRLF + one space. Fold on UTF-8 bytes,
// never inside a multi-byte character (the first version folded on JS chars and broke on "—").
function fold(line) {
  const enc = new TextEncoder();
  const out = [];
  let cur = '';
  let limit = 75;
  for (const ch of line) {
    if (enc.encode(cur + ch).length > limit) {
      out.push(cur);
      cur = ch;
      limit = 74; // continuation lines start with a space
    } else {
      cur += ch;
    }
  }
  out.push(cur);
  return out.join(CRLF + ' ');
}

const utc = (d) => d.toISOString().replace(/[-:]/g, '').replace(/\.\d{3}/, '');
const day = (d) => d.toISOString().slice(0, 10).replace(/-/g, '');
const addDays = (d, n) => new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), d.getUTCDate() + n));
const monthName = (y, m) => new Date(Date.UTC(y, m, 1)).toLocaleString('en-US', { month: 'long', year: 'numeric', timeZone: 'UTC' });

export function leagueCalendar({ leagueId, leagueName, draftAt, firstMonth, seasonMonths, appUrl, now = new Date() }) {
  const lines = ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//Alpha Draft//League calendar//EN', 'CALSCALE:GREGORIAN', 'METHOD:PUBLISH', `X-WR-CALNAME:${text(leagueName)} (Alpha Draft)`];
  const stamp = utc(now);
  const event = (uid, props) => {
    lines.push('BEGIN:VEVENT', `UID:${uid}@alphadraft`, `DTSTAMP:${stamp}`, ...props, 'END:VEVENT');
  };
  if (draftAt) {
    const start = new Date(draftAt);
    event(`league-${leagueId}-draft`, [
      `DTSTART:${utc(start)}`, `DTEND:${utc(new Date(start.getTime() + 3600_000))}`,
      `SUMMARY:${text(`${leagueName}: draft day`)}`,
      `DESCRIPTION:${text(`Six rounds, snake order. Join the draft room: ${appUrl}/leagues/${leagueId}/draft`)}`,
      `URL:${appUrl}/leagues/${leagueId}/draft`,
      'BEGIN:VALARM', 'ACTION:DISPLAY', 'DESCRIPTION:Draft starts in 15 minutes', 'TRIGGER:-PT15M', 'END:VALARM',
    ]);
  }
  const [y0, m0] = firstMonth.split('-').map(Number);
  for (let i = 0; i < seasonMonths; i++) {
    const y = y0 + Math.floor((m0 - 1 + i) / 12), m = (m0 - 1 + i) % 12;
    const first = new Date(Date.UTC(y, m, 1));
    const label = monthName(y, m);
    // Calls for month i are set during month i-1 and lock when month i starts.
    event(`league-${leagueId}-calls-${i}`, [
      `DTSTART;VALUE=DATE:${day(addDays(first, -1))}`, `DTEND;VALUE=DATE:${day(first)}`,
      `SUMMARY:${text(`${leagueName}: set ${label} calls (long/short + 2x)`)}`,
      `DESCRIPTION:${text(`Calls lock when ${label} starts. ${appUrl}/leagues/${leagueId}/calls`)}`,
      'BEGIN:VALARM', 'ACTION:DISPLAY', 'DESCRIPTION:Calls lock tonight', 'TRIGGER:PT9H', 'END:VALARM',
    ]);
    const next = new Date(Date.UTC(y, m + 1, 1));
    event(`league-${leagueId}-scored-${i}`, [
      `DTSTART;VALUE=DATE:${day(next)}`, `DTEND;VALUE=DATE:${day(addDays(next, 1))}`,
      `SUMMARY:${text(`${leagueName}: ${label} scored`)}`,
      `URL:${appUrl}/leagues/${leagueId}/standings`,
      'TRANSP:TRANSPARENT',
    ]);
  }
  lines.push('END:VCALENDAR');
  return lines.map(fold).join(CRLF) + CRLF;
}

// ---- checks ----------------------------------------------------------------------------------
if (process.argv[1]?.endsWith('league-calendar.mjs')) {
  const ics = leagueCalendar({
    leagueId: 7, leagueName: 'Wall Street Bets, Semicolons; and Commas — Test League', draftAt: '2027-01-24T23:00:00Z',
    firstMonth: '2027-02', seasonMonths: 12, appUrl: 'https://alpha-draft.example', now: new Date('2026-12-18T00:00:00Z'),
  });
  const enc = new TextEncoder();
  const physical = ics.split(CRLF).slice(0, -1);
  const checks = {
    'every line ends with CRLF': !/[^\r]\n/.test(ics),
    'no physical line over 75 octets': physical.every((l) => enc.encode(l).length <= 75),
    // ^ anchors matter: a bare /END:/ also matches DTEND: (the first run of this check failed on that)
    'BEGIN/END balanced': (ics.match(/^BEGIN:/gm) || []).length === (ics.match(/^END:/gm) || []).length,
    'every VEVENT has UID, DTSTAMP, DTSTART': ics.split('BEGIN:VEVENT').slice(1).every((e) => /UID:/.test(e) && /DTSTAMP:/.test(e) && /DTSTART/.test(e)),
    'commas and semicolons escaped': ics.includes('Semicolons\\; and Commas'),
    'unfolds back to the original text': ics.replace(/\r\n /g, '').includes('Wall Street Bets\\, Semicolons\\; and Commas — Test League'),
    'events: 1 draft + 12 x 2': (ics.match(/BEGIN:VEVENT/g) || []).length === 25,
    'year rollover (Jan 2028 is month 12)': ics.replace(/\r\n /g, '').includes('set January 2028 calls'),
  };
  console.log(ics.split(CRLF).slice(0, 24).join('\n'));
  console.log('...');
  console.log(`bytes: ${enc.encode(ics).length}`);
  for (const [name, ok] of Object.entries(checks)) console.log(`${ok ? 'PASS' : 'FAIL'}  ${name}`);
  if (!Object.values(checks).every(Boolean)) process.exitCode = 1;
}
