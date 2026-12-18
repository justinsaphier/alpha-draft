// Dates and choices for a league's schedule, shared by the create, join and settings pages.

export const LEAGUE_SIZES = [6, 7, 8, 9, 10];
export const SEASON_LENGTHS = Array.from({ length: 12 }, (_, i) => i + 1);
export const PICK_TIMERS = [30, 60, 90, 120, 180, 300, 600];
export const MAX_LEAGUE_NAME = 60;
export const MAX_TEAM_NAME = 40;

const MONTH_NAME = new Intl.DateTimeFormat('en-US', { month: 'long', year: 'numeric' });
const DRAFT_TIME = new Intl.DateTimeFormat('en-US', {
  weekday: 'short',
  month: 'short',
  day: 'numeric',
  hour: 'numeric',
  minute: '2-digit',
});

const pad = (n) => String(n).padStart(2, '0');
const toKey = (date) => `${date.getFullYear()}-${pad(date.getMonth() + 1)}`;

// "2027-01" -> "January 2027"; '' when it is not a month.
export function monthName(key) {
  const match = /^(\d{4})-(\d{2})$/.exec(key ?? '');
  return match ? MONTH_NAME.format(new Date(Number(match[1]), Number(match[2]) - 1, 1)) : '';
}

// The next `count` months as "yyyy-mm", starting with the one after `from`. Calls are made the month
// before, so next month is the first that leaves time for them. `keep` (a league's saved month) is
// always included, so a form never drops it.
export function upcomingMonths(from = new Date(), count = 12, keep = null) {
  const months = Array.from({ length: count }, (_, i) => toKey(new Date(from.getFullYear(), from.getMonth() + 1 + i, 1)));
  return keep && !months.includes(keep) ? [keep, ...months].sort() : months;
}

// "January 2027 to March 2027", or one month's name for a one-month season.
export function seasonSpan(firstMonth, months) {
  const first = monthName(firstMonth);
  if (!first) return '';
  if (Number(months) === 1) return first;
  const [year, month] = firstMonth.split('-').map(Number);
  return `${first} to ${monthName(toKey(new Date(year, month - 2 + Number(months), 1)))}`;
}

export function monthCount(months) {
  return `${months} ${Number(months) === 1 ? 'month' : 'months'}`;
}

export function pickTimerLabel(seconds) {
  const s = Number(seconds);
  if (s >= 60 && s % 60 === 0) return `${s / 60} ${s === 60 ? 'minute' : 'minutes'}`;
  return `${s} seconds`;
}

// A stored UTC moment as the value a datetime-local input takes (the viewer's local time).
export function toLocalInput(iso) {
  if (!iso) return '';
  const d = new Date(iso);
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

// The other way: what the input holds as an ISO instant, or null when it is empty or unfinished.
export function fromLocalInput(value) {
  if (!value) return null;
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}

// "Sat, Jan 2, 7:00 PM" in the viewer's time zone.
export function draftTime(iso) {
  const date = new Date(iso);
  return iso && !Number.isNaN(date.getTime()) ? DRAFT_TIME.format(date) : '';
}

// How long until a moment, in its two biggest units: "2d 4h", "3h 10m", "12m", "under a minute".
export function timeUntil(iso, now = Date.now()) {
  const minutes = Math.floor((new Date(iso).getTime() - now) / 60_000);
  if (Number.isNaN(minutes)) return '';
  if (minutes < 1) return 'under a minute';
  const days = Math.floor(minutes / 1440);
  const hours = Math.floor((minutes % 1440) / 60);
  if (days > 0) return hours > 0 ? `${days}d ${hours}h` : `${days}d`;
  if (hours > 0) return minutes % 60 > 0 ? `${hours}h ${minutes % 60}m` : `${hours}h`;
  return `${minutes}m`;
}

// What is wrong with the form's values, by field; {} when it is fine.
export function leagueErrors({ name }) {
  return name.trim() ? {} : { name: 'Give your league a name.' };
}

export function scheduleErrors({ scheduleDraft, draftAt }, now = Date.now()) {
  if (!scheduleDraft) return {};
  const iso = fromLocalInput(draftAt);
  if (!iso) return { draftAt: 'Choose a date and time, or start the draft yourself.' };
  return new Date(iso).getTime() <= now ? { draftAt: 'Choose a time in the future.' } : {};
}

export function teamErrors({ teamName }) {
  return teamName.trim() ? {} : { teamName: 'Give your team a name.' };
}

// The invite code in what someone pasted: the whole link, or the code itself ("abcd-efgh" is fine).
export function inviteCodeFrom(text) {
  const trimmed = (text ?? '').trim();
  const linked = /\/join\/([^/?#\s]+)/.exec(trimmed);
  return (linked ? linked[1] : trimmed).replace(/[\s-]/g, '').toUpperCase();
}
