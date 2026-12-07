// Turns league data into chart series and bar widths. Kept free of React so it is easy to test.

const MONTHS = { Jan: 0, Feb: 1, Mar: 2, Apr: 3, May: 4, Jun: 5, Jul: 6, Aug: 7, Sep: 8, Oct: 9, Nov: 10, Dec: 11 };

// 'Oct 2026' -> { year: 2026, month: 9 } (month is 0-based), or null.
function parseMonthLabel(label) {
  const match = /^([A-Z][a-z]{2}) (\d{4})$/.exec(label ?? '');
  if (!match || !(match[1] in MONTHS)) return null;
  return { year: Number(match[2]), month: MONTHS[match[1]] };
}

const pad = (n) => String(n).padStart(2, '0');
const isoDay = (year, month, day) => `${year}-${pad(month + 1)}-${pad(day)}`;
const lastDay = (year, month) => new Date(Date.UTC(year, month + 1, 0)).getUTCDate();

// Each team's running points total as a time series for the price chart:
//   { [teamId]: [{ time: '2026-10-01', value: 0 }, { time: '2026-10-31', value: 4.1 }, ...] }
// The series starts at 0 on the first day of the season, adds a point at the end of every
// finished month, and ends at `today` with the live month included (when a month is live).
export function seasonSeries(standings, monthLabels, today = new Date()) {
  const first = parseMonthLabel(monthLabels?.[0]);
  if (!Array.isArray(standings) || standings.length === 0 || !first) return {};
  const times = [isoDay(first.year, first.month, 1)];
  const played = (monthLabels ?? []).filter((_, i) => standings.some((row) => row.monthly?.[i] != null)).length;
  for (let i = 0; i < played; i += 1) {
    const m = parseMonthLabel(monthLabels[i]);
    times.push(isoDay(m.year, m.month, lastDay(m.year, m.month)));
  }
  const todayIso = isoDay(today.getFullYear(), today.getMonth(), today.getDate());
  const hasLive = standings.some((row) => row.live != null) && todayIso > times[times.length - 1];

  const series = {};
  for (const row of standings) {
    let running = 0;
    const points = [{ time: times[0], value: 0 }];
    for (let i = 0; i < played; i += 1) {
      running += Number(row.monthly?.[i] ?? 0);
      points.push({ time: times[i + 1], value: round(running) });
    }
    if (hasLive) points.push({ time: todayIso, value: round(running + Number(row.live ?? 0)) });
    series[row.teamId] = points;
  }
  return series;
}

// One point per calendar day between the given points, filled in on a straight line. The chart
// gives every point an equal slot, so daily points make the time axis proportional to real time.
export function fillDays(points) {
  if (!Array.isArray(points) || points.length < 2) return points ?? [];
  const day = 86_400_000;
  const out = [];
  for (let i = 0; i < points.length - 1; i += 1) {
    const from = Date.parse(`${points[i].time}T00:00:00Z`);
    const to = Date.parse(`${points[i + 1].time}T00:00:00Z`);
    const steps = Math.max(1, Math.round((to - from) / day));
    for (let k = 0; k < steps; k += 1) {
      const value = points[i].value + ((points[i + 1].value - points[i].value) * k) / steps;
      out.push({ time: new Date(from + k * day).toISOString().slice(0, 10), value: round(value) });
    }
  }
  out.push(points[points.length - 1]);
  return out;
}

// Width (0-50, in percent of a centred track) for a diverging bar: the largest absolute value
// fills one half of the track.
export function barWidth(value, values) {
  const max = Math.max(0, ...values.map((v) => Math.abs(Number(v) || 0)));
  if (max === 0) return 0;
  return Math.round((Math.abs(Number(value) || 0) / max) * 5000) / 100;
}

function round(value) {
  return Math.round(value * 100) / 100;
}
