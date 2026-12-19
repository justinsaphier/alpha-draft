import { livePoints } from '../live/livePoints.js';

// The scoreboard (GET /leagues/{id}/scoreboard) at live prices: every team's month and season points
// worked out again from its calls, and the teams ranked by the month. A team gains `rows`, its calls
// with returns and points. A board that is not live comes back as the server sent it.
export function liveBoard(board, quotes = {}) {
  if (!board?.live) return board;
  const teams = board.teams.map((team) => {
    const { rows, total } = livePoints(team.positions, quotes);
    return {
      ...team,
      monthPoints: total,
      seasonPoints: team.seasonPoints - (team.monthPoints ?? 0) + total,
      // price is what CallResults shows until a live quote arrives.
      rows: rows.map((row) => ({ ...row, price: row.livePrice })),
    };
  });
  // Sorting keeps the server's order for ties, so level teams do not swap places every second.
  const seasonRank = ranks(teams, 'seasonPoints');
  const monthRank = ranks(teams, 'monthPoints');
  return {
    ...board,
    teams: teams
      .map((team) => ({ ...team, rank: monthRank.get(team.teamId), seasonRank: seasonRank.get(team.teamId) }))
      .sort((a, b) => a.rank - b.rank),
  };
}

function ranks(teams, field) {
  const sorted = [...teams].sort((a, b) => b[field] - a[field]);
  return new Map(sorted.map((team, index) => [team.teamId, index + 1]));
}

// Every ticker on the board, for the live quotes.
export function boardTickers(board) {
  if (!board?.live) return [];
  return board.teams.flatMap((team) => (team.positions ?? []).map((position) => position.ticker));
}
