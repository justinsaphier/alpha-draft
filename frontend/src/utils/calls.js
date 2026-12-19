import { livePoints } from '../live/livePoints.js';
import { fmtPts } from './points.js';

// The month whose calls you set now: the first month before the season, otherwise the one after the
// live month. On the last month and after the season there is nothing to set, so the latest month.
export function defaultCallsMonth(summary) {
  const last = summary.monthLabels.length - 1;
  if (summary.status === 'IN_SEASON') return Math.min(summary.currentMonth + 1, last);
  return summary.status === 'COMPLETE' ? last : 0;
}

// ?month=3 is the season's third month, index 2. Anything else (or a month the season does not have)
// gives null.
export function monthFromParam(value, count) {
  const month = /^\d{1,2}$/.test(value ?? '') ? Number(value) - 1 : -1;
  return month >= 0 && month < count ? month : null;
}

// What the month strip shows under each month: its points, live, open, or nothing yet. row is the
// team's standings row.
export function monthItems(summary, row) {
  const open = summary.status === 'PRESEASON' ? 0 : summary.status === 'IN_SEASON' ? summary.currentMonth + 1 : -1;
  return summary.monthLabels.map((label, index) => {
    const points = row?.monthly?.[index];
    if (points != null) return { index, label, note: fmtPts(points), tone: pointsTone(points) };
    if (summary.status === 'IN_SEASON' && index === summary.currentMonth) return { index, label, note: 'Live', tone: 'live' };
    return { index, label, note: index === open ? 'Open' : 'Later', tone: index === open ? 'open' : '' };
  });
}

export function pointsTone(points) {
  if (points == null || Math.abs(points) < 0.05) return 'muted';
  return points > 0 ? 'pos' : 'neg';
}

// A started month's calls with each stock's return and points, and the total. While the month is
// live, quotes (from useLiveQuotes) make them tick; a finished month keeps its closing prices. A
// stock without a call or without both prices has null points and adds nothing, as in the standings.
export function scoreSheet(sheet, quotes = {}) {
  const picks = sheet?.picks ?? [];
  const rows = picks.map((pick) => ({ ...pick, livePrice: sheet.finished ? pick.endPrice : pick.price }));
  const scored = livePoints(rows, sheet?.finished ? {} : quotes).rows.map((row) => {
    const priced = row.livePrice !== null && Number(row.startPrice) > 0;
    return { ...row, returnPct: priced ? row.returnPct : null, points: priced && row.direction ? row.points : null };
  });
  return { rows: scored, total: scored.reduce((sum, row) => sum + (row.points ?? 0), 0) };
}

// The points other calls would have scored, from what-if picks and { directions, levered }.
export function scoreCalls(picks, directions, levered) {
  return livePoints(
    picks
      .filter((pick) => pick.returnPct != null)
      .map((pick) => ({
        ticker: pick.ticker,
        direction: directions[pick.ticker],
        levered: levered === pick.ticker,
        startPrice: pick.startPrice,
        livePrice: pick.endPrice,
      })),
  );
}

// The calls that would have scored the most: the right way on every stock, 2x on the biggest move.
export function perfectCalls(picks) {
  const directions = {};
  let levered = null;
  let biggest = -1;
  for (const pick of picks) {
    directions[pick.ticker] = pick.returnPct == null ? (pick.direction ?? 'LONG') : pick.returnPct < 0 ? 'SHORT' : 'LONG';
    if (pick.returnPct != null && Math.abs(pick.returnPct) > biggest) {
      biggest = Math.abs(pick.returnPct);
      levered = pick.ticker;
    }
  }
  return { directions, levered };
}

// How often the left team beat the right one, month by month: { wins, losses, ties, played }.
export function headToHead(left, right) {
  const played = Math.min(left?.monthly?.length ?? 0, right?.monthly?.length ?? 0);
  const record = { wins: 0, losses: 0, ties: 0, played };
  for (let i = 0; i < played; i += 1) {
    const gap = left.monthly[i] - right.monthly[i];
    if (Math.abs(gap) < 1e-9) record.ties += 1;
    else if (gap > 0) record.wins += 1;
    else record.losses += 1;
  }
  return record;
}
