// Spike: everything below is computed from data Alpha Draft already stores (call picks + month
// returns), with no new data source and no schema. Research only, not app code.
//
// Tests five Part 2 ideas on a seeded synthetic league:
//   1. what-if: perfect month, autopilot (all long, same 2x), best single flip
//   2. all-play record (each month, how many teams you beat) -> luck-free strength
//   3. power rankings (season points, last month, all-play)
//   4. market ghost: "S&P 500 equal weight, all long, 2x on nothing" scored like a team
//   5. monthly recap headlines + achievements
//
// Run: node docs/research/spikes/league-insights.mjs   (prints a sample recap and timings)
// Points use Scoring.java: sign(direction) * return% * (levered ? 2 : 1).

export const points = (ret, dir, lev) => (dir === 'SHORT' ? -1 : 1) * ret * 100 * (lev ? 2 : 1);

// ---- 1. what-if -------------------------------------------------------------------------------
// picks: [{ticker, direction, levered, ret}] for one team-month
export function whatIf(picks) {
  const actual = sum(picks.map((p) => points(p.ret, p.direction, p.levered)));
  // perfect: every sign right, 2x on the biggest absolute move
  const abs = picks.map((p) => Math.abs(p.ret) * 100);
  const perfect = sum(abs) + Math.max(...abs);
  // autopilot: all long, 2x kept where it was (what your roster did with no calls)
  const autopilot = sum(picks.map((p) => points(p.ret, 'LONG', p.levered)));
  // best single change: flip one direction, or move the 2x
  let best = { gain: 0, text: null };
  for (const p of picks) {
    const flipped = points(p.ret, p.direction === 'LONG' ? 'SHORT' : 'LONG', p.levered) - points(p.ret, p.direction, p.levered);
    if (flipped > best.gain) best = { gain: flipped, text: `calling ${p.ticker} ${p.direction === 'LONG' ? 'short' : 'long'}` };
  }
  const lev = picks.find((p) => p.levered);
  for (const p of picks) {
    if (p === lev) continue;
    const moved = points(p.ret, p.direction, true) - points(p.ret, p.direction, false)
      - (points(lev.ret, lev.direction, true) - points(lev.ret, lev.direction, false));
    if (moved > best.gain) best = { gain: moved, text: `putting the 2x on ${p.ticker} instead of ${lev.ticker}` };
  }
  return { actual, perfect, autopilot, callSkill: actual - autopilot, efficiency: perfect ? actual / perfect : 0, bestMove: best };
}

// ---- 2. all-play ------------------------------------------------------------------------------
// monthScores: {teamId: points} for one month -> {teamId: {w, l, t}}
export function allPlay(monthScores) {
  const ids = Object.keys(monthScores);
  const out = {};
  for (const a of ids) {
    out[a] = { w: 0, l: 0, t: 0 };
    for (const b of ids) {
      if (a === b) continue;
      const d = monthScores[a] - monthScores[b];
      if (Math.abs(d) < 1e-9) out[a].t++; else if (d > 0) out[a].w++; else out[a].l++;
    }
  }
  return out;
}

// ---- 3. power rankings ------------------------------------------------------------------------
// Weighted score of three percentiles: season total (50%), latest month (25%), all-play win% (25%).
export function powerRankings(scoresByMonth, prevRanks = {}) {
  const ids = Object.keys(scoresByMonth[0]);
  const season = Object.fromEntries(ids.map((id) => [id, sum(scoresByMonth.map((m) => m[id]))]));
  const last = scoresByMonth[scoresByMonth.length - 1];
  const ap = Object.fromEntries(ids.map((id) => [id, { w: 0, g: 0 }]));
  for (const m of scoresByMonth) {
    const r = allPlay(m);
    for (const id of ids) { ap[id].w += r[id].w + r[id].t / 2; ap[id].g += ids.length - 1; }
  }
  const pct = (obj) => { const sorted = [...ids].sort((a, b) => obj[a] - obj[b]); return Object.fromEntries(sorted.map((id, i) => [id, ids.length > 1 ? i / (ids.length - 1) : 1])); };
  const ps = pct(season), pl = pct(last), pa = pct(Object.fromEntries(ids.map((id) => [id, ap[id].w / ap[id].g])));
  const rows = ids.map((id) => ({ id, score: 0.5 * ps[id] + 0.25 * pl[id] + 0.25 * pa[id], season: season[id], allPlay: `${ap[id].w}-${ap[id].g - ap[id].w}` }));
  rows.sort((a, b) => b.score - a.score || b.season - a.season);
  rows.forEach((r, i) => { r.rank = i + 1; r.move = prevRanks[r.id] ? prevRanks[r.id] - r.rank : 0; });
  return rows;
}

// ---- 4. market ghost --------------------------------------------------------------------------
// The same 6 + 1 structure, all long, applied to the equal-weight average of every pool stock:
// 7 x mean return (six spots plus the 2x copy). Benchmarks "did the league beat just buying?"
export const marketGhost = (allPoolReturns) => 7 * mean(allPoolReturns) * 100;

// ---- 5. recap + achievements ------------------------------------------------------------------
export function recap({ monthLabel, teams, picksByTeam, scores, prevStandings, standings, ghost }) {
  const lines = [];
  const ranked = Object.entries(scores).sort((a, b) => b[1] - a[1]);
  const [topId, topPts] = ranked[0];
  const [lowId, lowPts] = ranked[ranked.length - 1];
  lines.push(`${teams[topId]} won ${monthLabel} with ${fmt(topPts)} points; ${teams[lowId]} brought up the rear at ${fmt(lowPts)}.`);
  const beat = ranked.filter(([, p]) => p > ghost).length;
  lines.push(`The market ghost (S&P 500, all long) scored ${fmt(ghost)}: ${beat} of ${ranked.length} teams beat it.`);
  // best and worst single call
  const calls = Object.entries(picksByTeam).flatMap(([id, ps]) => ps.map((p) => ({ id, ...p, pts: points(p.ret, p.direction, p.levered) })));
  calls.sort((a, b) => b.pts - a.pts);
  const best = calls[0], worst = calls[calls.length - 1];
  lines.push(`Call of the month: ${teams[best.id]} went ${best.direction.toLowerCase()} ${best.ticker}${best.levered ? ' with the 2x' : ''} (${pct(best.ret)}) for ${fmt(best.pts)}.`);
  lines.push(`Ouch: ${possessive(teams[worst.id])} ${worst.direction.toLowerCase()} on ${worst.ticker}${worst.levered ? ' (2x!)' : ''} cost ${fmt(worst.pts)}.`);
  const shortWins = calls.filter((c) => c.direction === 'SHORT' && c.pts > 0).length;
  const shorts = calls.filter((c) => c.direction === 'SHORT').length;
  if (shorts) lines.push(`Shorts went ${shortWins} for ${shorts}.`);
  // biggest climber
  if (prevStandings) {
    const climb = Object.keys(standings).map((id) => ({ id, d: prevStandings[id] - standings[id] })).sort((a, b) => b.d - a.d)[0];
    if (climb.d > 0) lines.push(`${teams[climb.id]} climbed ${climb.d} place${climb.d > 1 ? 's' : ''} to #${standings[climb.id]}.`);
  }
  // near-perfect months
  // At most one "regret" line: the first run printed one per team and read like a wall of shame.
  let regret = null;
  for (const [id, ps] of Object.entries(picksByTeam)) {
    const w = whatIf(ps);
    if (ps.every((p) => points(p.ret, p.direction, false) > 0)) lines.push(`${teams[id]} called all six right.`);
    else if (w.callSkill <= -10 && (!regret || w.callSkill < regret.w.callSkill)) regret = { id, w };
  }
  if (regret) lines.push(`${teams[regret.id]} would have scored ${fmt(regret.w.autopilot)} just going all long (actual ${fmt(regret.w.actual)}).`);
  return lines;
}

export const ACHIEVEMENTS = [
  { id: 'clean-sweep', label: 'Clean sweep', test: (ps) => ps.every((p) => points(p.ret, p.direction, false) > 0), desc: 'All six calls right in one month' },
  { id: 'bear-hunter', label: 'Bear hunter', test: (ps) => ps.filter((p) => p.direction === 'SHORT' && p.ret < -0.1).length >= 1, desc: 'A short on a stock that fell 10%+' },
  { id: 'big-swing', label: 'Big swing', test: (ps) => ps.some((p) => p.levered && points(p.ret, p.direction, true) >= 20), desc: '2x pick worth 20+ points' },
  { id: 'contrarian', label: 'Contrarian', test: (ps) => ps.filter((p) => p.direction === 'SHORT').length >= 4, desc: 'Four or more shorts in a month' },
  { id: 'faceplant', label: 'Faceplant', test: (ps) => ps.some((p) => p.levered && points(p.ret, p.direction, true) <= -20), desc: '2x pick lost 20+ points (a badge of honour)' },
];

// ---- helpers + demo ---------------------------------------------------------------------------
// "Short Kings" -> "Short Kings'", "Bot Beta" -> "Bot Beta's" (found by running the spike)
function possessive(name) { return name.endsWith('s') ? `${name}'` : `${name}'s`; }
function sum(a) { return a.reduce((s, x) => s + x, 0); }
function mean(a) { return a.length ? sum(a) / a.length : 0; }
function fmt(n) { return `${n >= 0 ? '+' : ''}${n.toFixed(1)}`; }
function pct(r) { return `${r >= 0 ? '+' : ''}${(r * 100).toFixed(1)}%`; }
function rng(seed) { let s = seed >>> 0; return () => ((s = (s * 1664525 + 1013904223) >>> 0) / 2 ** 32); }
function normal(r) { const u = 1 - r(), v = r(); return Math.sqrt(-2 * Math.log(u)) * Math.cos(2 * Math.PI * v); }

if (import.meta.url === `file:///${process.argv[1].replace(/\\/g, '/')}` || process.argv[1]?.endsWith('league-insights.mjs')) {
  const r = rng(42);
  const teams = { 1: 'Bull Moose', 2: 'Short Kings', 3: 'Theta Gang', 4: 'Dip Buyers', 5: 'Bot Alpha', 6: 'Bot Beta', 7: 'Index Huggers', 8: 'YOLO Capital' };
  const tickers = ['AAPL', 'JPM', 'JNJ', 'XOM', 'CAT', 'NEE', 'MSFT', 'GS', 'PFE', 'CVX', 'HD', 'T', 'NVDA', 'BAC', 'UNH', 'LIN', 'GE', 'DUK',
    'ORCL', 'BLK', 'MRK', 'COP', 'DE', 'VZ', 'ADBE', 'MS', 'ABBV', 'SLB', 'UPS', 'SO', 'CRM', 'AXP', 'LLY', 'EOG', 'BA', 'META',
    'AMD', 'C', 'KO', 'APD', 'NKE', 'NFLX', 'INTC', 'SCHW', 'PG', 'DOW', 'MCD', 'DIS'];
  const months = ['Jan', 'Feb', 'Mar', 'Apr'];
  const pool = Array.from({ length: 503 }, () => 0);
  const scoresByMonth = [];
  const t0 = performance.now();
  let prevStand = null, prevRanks = {};
  for (const [mi, label] of months.entries()) {
    const retOf = {};
    tickers.forEach((t) => (retOf[t] = 0.008 + 0.08 * normal(r)));
    const poolRets = pool.map(() => 0.008 + 0.08 * normal(r));
    const picksByTeam = {};
    for (const id of Object.keys(teams)) {
      const mine = tickers.slice((id - 1) * 6, id * 6);
      const lev = Math.floor(r() * 6);
      picksByTeam[id] = mine.map((t, i) => ({ ticker: t, direction: r() < 0.7 ? 'LONG' : 'SHORT', levered: i === lev, ret: retOf[t] }));
    }
    const scores = Object.fromEntries(Object.entries(picksByTeam).map(([id, ps]) => [id, sum(ps.map((p) => points(p.ret, p.direction, p.levered)))]));
    scoresByMonth.push(scores);
    const season = Object.fromEntries(Object.keys(teams).map((id) => [id, sum(scoresByMonth.map((m) => m[id]))]));
    const order = Object.keys(season).sort((a, b) => season[b] - season[a]);
    const stand = Object.fromEntries(order.map((id, i) => [id, i + 1]));
    const lines = recap({ monthLabel: label, teams, picksByTeam, scores, prevStandings: prevStand, standings: stand, ghost: marketGhost(poolRets) });
    const pr = powerRankings(scoresByMonth, prevRanks);
    console.log(`\n=== ${label} recap ===`);
    lines.forEach((l) => console.log(' - ' + l));
    console.log(' Power rankings: ' + pr.map((x) => `${x.rank}. ${teams[x.id]} (${x.allPlay}${x.move ? (x.move > 0 ? ` ▲${x.move}` : ` ▼${-x.move}`) : ''})`).join(', '));
    const w = whatIf(picksByTeam[1]);
    console.log(` What-if for ${teams[1]}: actual ${fmt(w.actual)}, perfect ${fmt(w.perfect)}, all-long ${fmt(w.autopilot)}, call skill ${fmt(w.callSkill)}, best fix: ${w.bestMove.text ?? 'none'} (+${w.bestMove.gain.toFixed(1)})`);
    const earned = Object.entries(picksByTeam).flatMap(([id, ps]) => ACHIEVEMENTS.filter((a) => a.test(ps)).map((a) => `${teams[id]}: ${a.label}`));
    console.log(' Badges: ' + (earned.join('; ') || 'none'));
    prevStand = stand;
    prevRanks = Object.fromEntries(pr.map((x) => [x.id, x.rank]));
  }
  console.log(`\nComputed 4 months x 8 teams (recap, power rankings, what-if, badges) in ${(performance.now() - t0).toFixed(1)} ms`);
}
