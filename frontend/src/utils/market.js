const NEW_YORK_PARTS = new Intl.DateTimeFormat('en-US', {
  timeZone: 'America/New_York',
  weekday: 'short',
  hour: 'numeric',
  minute: 'numeric',
  hourCycle: 'h23',
});

const OPEN_MINUTE = 9 * 60 + 30; // 9:30 AM
const CLOSE_MINUTE = 16 * 60; // 4:00 PM
const PRE_MARKET_MINUTE = 4 * 60; // 4:00 AM
const AFTER_HOURS_END = 20 * 60; // 8:00 PM

// The US stock market's session at a moment, in New York time. Exchange holidays are not modelled,
// so a holiday reads as a normal weekday.
//   { open: true,  phase: 'open',   label: 'Market open' }
//   { open: false, phase: 'pre' | 'after' | 'closed', label: ... }
export function marketSession(date = new Date()) {
  const parts = Object.fromEntries(NEW_YORK_PARTS.formatToParts(date).map((p) => [p.type, p.value]));
  const minute = (Number(parts.hour) % 24) * 60 + Number(parts.minute);
  if (parts.weekday === 'Sat' || parts.weekday === 'Sun') {
    return { open: false, phase: 'closed', label: 'Market closed' };
  }
  if (minute >= OPEN_MINUTE && minute < CLOSE_MINUTE) {
    return { open: true, phase: 'open', label: 'Market open' };
  }
  if (minute >= PRE_MARKET_MINUTE && minute < OPEN_MINUTE) {
    return { open: false, phase: 'pre', label: 'Pre-market' };
  }
  if (minute >= CLOSE_MINUTE && minute < AFTER_HOURS_END) {
    return { open: false, phase: 'after', label: 'After hours' };
  }
  return { open: false, phase: 'closed', label: 'Market closed' };
}
