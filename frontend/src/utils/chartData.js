// Turns league data into rows for the Recharts charts. Kept free of React so it is easy to test.

// Each team's running points total, one row per finished month plus "Live" when a month is in
// play. Rows look like { label: 'Dec 2026', 12: 4.1, 13: -2.0 } keyed by teamId; the first row is
// 'Start' with every team at 0, so even a one-month season draws a line.
export function cumulativeSeries(standings, monthLabels) {
  if (!Array.isArray(standings) || standings.length === 0) {
    return [];
  }
  const played = monthLabels.filter((_, i) => standings.some((row) => row.monthly?.[i] != null)).length;
  const running = Object.fromEntries(standings.map((row) => [row.teamId, 0]));
  const rows = [{ label: 'Start', ...running }];
  for (let i = 0; i < played; i += 1) {
    const point = { label: monthLabels[i] };
    for (const row of standings) {
      running[row.teamId] += Number(row.monthly?.[i] ?? 0);
      point[row.teamId] = round(running[row.teamId]);
    }
    rows.push(point);
  }
  if (standings.some((row) => row.live != null)) {
    const point = { label: 'Live' };
    for (const row of standings) {
      point[row.teamId] = round(running[row.teamId] + Number(row.live ?? 0));
    }
    rows.push(point);
  }
  return rows;
}

// Season totals (with this month's live points) per team, best first: [{ name, color, points }].
export function totalsByTeam(standings) {
  return (standings ?? [])
    .map((row) => ({
      teamId: row.teamId,
      name: row.name,
      color: row.color,
      points: round(Number(row.total ?? 0) + Number(row.live ?? 0)),
    }))
    .sort((a, b) => b.points - a.points);
}

// This month's points per holding, largest first: [{ ticker, points, levered }].
export function pointsByHolding(live) {
  return (live ?? [])
    .map((row) => ({ ticker: row.ticker, points: round(Number(row.points ?? 0)), levered: Boolean(row.levered) }))
    .sort((a, b) => b.points - a.points);
}

function round(value) {
  return Math.round(value * 100) / 100;
}
