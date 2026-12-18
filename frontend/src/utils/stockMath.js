// Small pure helpers for the stock pages.

// 6.23 -> "+6.2%", null -> "—". Takes a percentage, not a fraction.
export function formatReturn(percent, digits = 1) {
  if (percent == null || !Number.isFinite(Number(percent))) {
    return '—';
  }
  const n = Number(percent);
  return `${n >= 0 ? '+' : ''}${n.toFixed(digits)}%`;
}

// The colour class for a signed number; the sign in the text says the same without colour.
export function toneOf(value) {
  if (value == null || !Number.isFinite(Number(value)) || Number(value) === 0) {
    return '';
  }
  return Number(value) > 0 ? 'pos' : 'neg';
}

const NEW_YORK_DAY = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/New_York' });

// Daily closes as chart points, with today's live price added at the end while it is newer than the
// last stored close. Once today's close is stored, the stored one stays: late trades after the close
// are not the day's price. Nothing is saved; the point moves with the quote.
export function withLivePoint(closes, quote) {
  const points = (closes ?? []).map((point) => ({ time: point.date, value: Number(point.close) }));
  const price = Number(quote?.price);
  if (points.length === 0 || !quote?.live || quote.at == null || !Number.isFinite(price)) {
    return points;
  }
  const day = NEW_YORK_DAY.format(new Date(quote.at));
  return day > points[points.length - 1].time ? [...points, { time: day, value: price }] : points;
}

// The percentage move from the first point to the last, or null with fewer than two.
export function changeOver(points) {
  if (!points || points.length < 2 || !points[0].value) {
    return null;
  }
  return (points[points.length - 1].value / points[0].value - 1) * 100;
}

// "3 h ago" for a headline; a date once it is more than a week old.
export function timeAgo(value, now = Date.now()) {
  const at = new Date(value).getTime();
  if (Number.isNaN(at)) {
    return '';
  }
  const minutes = Math.max(0, Math.round((now - at) / 60_000));
  if (minutes < 1) return 'just now';
  if (minutes < 60) return `${minutes} min ago`;
  const hours = Math.round(minutes / 60);
  if (hours < 24) return `${hours} h ago`;
  const days = Math.round(hours / 24);
  if (days <= 7) return `${days} ${days === 1 ? 'day' : 'days'} ago`;
  return new Date(at).toLocaleDateString('en-US', { month: 'short', day: 'numeric' });
}
