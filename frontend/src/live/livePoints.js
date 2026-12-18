function toNumber(value) {
  if (value === null || value === undefined || value === '') {
    return null;
  }
  const number = Number(value);
  return Number.isFinite(number) ? number : null;
}

// Month-to-date points for a team's calls at live prices. Rows are the calls, as GET
// /leagues/{id}/live returns them: { ticker, direction: 'LONG' | 'SHORT', levered, startPrice,
// livePrice }. quotes is useLiveQuotes(...); a row without a quote keeps its own livePrice.
//
// The arithmetic is exactly the backend's (SeasonService.liveBreakdown and Scoring.points), in
// the same order and in doubles, so the page shows the same points the server would:
//   return = live / start - 1, points = (SHORT ? -1 : 1) * return * 100 * (levered ? 2 : 1).
// Without a start or live price (or a start of 0) a row scores 0. Nothing is rounded here; format
// for display with fmtPts. Returns { rows: [{ ...row, livePrice, returnPct, points, live }], total }.
export function livePoints(rows, quotes = {}) {
  let total = 0;
  const scored = (rows ?? []).map((row) => {
    const quote = quotes?.[row.ticker];
    const livePrice = toNumber(quote ? quote.price : row.livePrice);
    const startPrice = toNumber(row.startPrice);
    let ret = 0;
    let points = 0;
    if (startPrice !== null && livePrice !== null && startPrice !== 0) {
      ret = livePrice / startPrice - 1;
      const sign = row.direction === 'SHORT' ? -1 : 1;
      points = sign * ret * 100 * (row.levered ? 2 : 1);
    }
    total += points;
    return { ...row, livePrice, returnPct: ret * 100, points, live: Boolean(quote?.live) };
  });
  return { rows: scored, total };
}
