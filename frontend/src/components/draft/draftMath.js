// Pure helpers for the draft room.

// The board as a grid: teams in round 1 order, and one row per round with each team's pick.
export function boardOf(picks) {
  const teams = picks
    .filter((p) => p.round === 1)
    .map((p) => ({ id: p.teamId, name: p.teamName, color: p.teamColor }));
  const roundCount = picks.reduce((max, p) => Math.max(max, p.round), 0);
  const byCell = new Map(picks.map((p) => [`${p.round}:${p.teamId}`, p]));
  const rows = Array.from({ length: roundCount }, (_, i) => ({
    round: i + 1,
    cells: teams.map((team) => byCell.get(`${i + 1}:${team.id}`) ?? null),
  }));
  return { teams, rows };
}

export const madePicks = (picks) => picks.filter((p) => p.ticker).sort((a, b) => b.overall - a.overall);

// The round that picks from a sector, or null when no roster spot takes it.
export function roundOfSector(rounds, sector) {
  return rounds.find((r) => r.sectors.includes(sector)) ?? null;
}

export function sortStocks(stocks, sort) {
  const number = (value, whenMissing) => (value == null ? whenMissing : Number(value));
  const compare = {
    ticker: (a, b) => a.ticker.localeCompare(b.ticker),
    name: (a, b) => a.name.localeCompare(b.name),
    closeHigh: (a, b) => number(b.lastClose, -Infinity) - number(a.lastClose, -Infinity),
    closeLow: (a, b) => number(a.lastClose, Infinity) - number(b.lastClose, Infinity),
    month: (a, b) => number(b.month, -Infinity) - number(a.month, -Infinity),
  }[sort];
  // Infinity - Infinity is NaN, which counts as equal; the ticker then decides.
  return [...stocks].sort((a, b) => compare(a, b) || a.ticker.localeCompare(b.ticker));
}

export function matches(stock, search) {
  const wanted = search.trim().toLowerCase();
  return !wanted || stock.ticker.toLowerCase().includes(wanted) || stock.name.toLowerCase().includes(wanted);
}

// "0:42", "9:05", "1:00:00". Counts down to 0:00 and stays there.
export function clockText(totalSeconds) {
  const left = Math.max(0, totalSeconds);
  const hours = Math.floor(left / 3600);
  const minutes = Math.floor((left % 3600) / 60);
  const seconds = String(left % 60).padStart(2, '0');
  return hours > 0 ? `${hours}:${String(minutes).padStart(2, '0')}:${seconds}` : `${minutes}:${seconds}`;
}

const MINUTE = 60_000;
const LOBBY_POLL = 20_000;
const HIDDEN_POLL = 10_000;

// How long until the board is loaded again, in ms, or null for not at all. now is the server's time.
//   Drafting: every 4 s, every 2 s when your pick is at most two away.
//   Lobby: every 20 s to see who has arrived, and again the moment the draft is due.
//   Tab hidden: paused, except for a player who still has a pick to make. They still need to hear that
//   they are up, so the board is checked every 10 s, and in the lobby when the draft is due.
export function pollDelay(draft, hidden, now) {
  if (!draft) return null;
  if (draft.status === 'DRAFTING') {
    if (hidden) return draft.myNextOverall == null ? null : HIDDEN_POLL;
    return draft.picksUntilMyTurn != null && draft.picksUntilMyTurn <= 2 ? 2000 : 4000;
  }
  if (draft.status !== 'REGISTRATION') return null;
  const until = draft.draftAt ? new Date(draft.draftAt).getTime() - now : null;
  if (hidden) {
    if (until == null || draft.myTeamId == null || until > 24 * 60 * MINUTE) return null;
    return Math.max(until + 1000, HIDDEN_POLL);
  }
  if (until == null || until < -2 * MINUTE) return LOBBY_POLL;
  return until > 0 ? Math.min(until + 1000, LOBBY_POLL) : 3000;
}

// "Your next pick: #14 (in 3 picks)".
export function nextPickText(draft) {
  if (draft.myNextOverall == null) return null;
  const away = draft.picksUntilMyTurn;
  if (away === 0) return 'You are on the clock';
  return `Your next pick: #${draft.myNextOverall} (${away === 1 ? 'up next' : `in ${away} picks`})`;
}

// The list with one ticker moved by delta places.
export function moved(list, ticker, delta) {
  const from = list.indexOf(ticker);
  const to = from + delta;
  if (from < 0 || to < 0 || to >= list.length) return list;
  const next = list.filter((t) => t !== ticker);
  next.splice(to, 0, ticker);
  return next;
}
