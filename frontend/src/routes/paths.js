// Every URL in the app, built in one place. Link with these instead of writing paths by hand, so a
// route can move without hunting down every link to it. The route table is in AppRoutes.jsx.
const segment = (value) => encodeURIComponent(String(value));
const league = (leagueId) => `/leagues/${segment(leagueId)}`;

export const paths = {
  home: () => '/',
  howToPlay: () => '/how-to-play',

  // Leagues
  leagues: () => '/leagues',
  newLeague: () => '/leagues/new',
  join: (inviteCode) => `/join/${segment(inviteCode)}`,

  // One league
  leagueHome: (leagueId) => league(leagueId),
  calls: (leagueId) => `${league(leagueId)}/calls`,
  standings: (leagueId) => `${league(leagueId)}/standings`,
  draft: (leagueId) => `${league(leagueId)}/draft`,
  stocks: (leagueId) => `${league(leagueId)}/stocks`,
  stock: (leagueId, ticker) => `${league(leagueId)}/stocks/${segment(ticker)}`,
  team: (leagueId, teamId) => `${league(leagueId)}/teams/${segment(teamId)}`,
  compare: (leagueId) => `${league(leagueId)}/compare`,
  // A month's recap (1-based season month), or the latest scored month without one.
  recap: (leagueId, month) => `${league(leagueId)}/recap${month == null ? '' : `/${segment(month)}`}`,
  powerRankings: (leagueId) => `${league(leagueId)}/power-rankings`,
  leagueSettings: (leagueId) => `${league(leagueId)}/settings`,
  // Trades and roster moves. proposeTrade(id, teamId) opens the offer form aimed at that team;
  // moves(id, ticker) opens add/drop with that free agent picked.
  trades: (leagueId) => `${league(leagueId)}/trades`,
  proposeTrade: (leagueId, withTeamId) =>
    `${league(leagueId)}/trades/new${withTeamId == null ? '' : `?with=${segment(withTeamId)}`}`,
  moves: (leagueId, addTicker) =>
    `${league(leagueId)}/moves${addTicker == null ? '' : `?add=${segment(addTicker)}`}`,
  transactions: (leagueId) => `${league(leagueId)}/transactions`,

  // Players
  profile: () => '/profile',
  user: (userId) => `/users/${segment(userId)}`,
  trophies: () => '/trophies',

  // Everything else
  allStocks: () => '/stocks',
  // A stock outside any league. Inside one, use stock(leagueId, ticker).
  anyStock: (ticker) => `/stocks/${segment(ticker)}`,
  // With a league id, the console opens on that league.
  admin: (leagueId) => (leagueId == null ? '/admin' : `/admin?league=${segment(leagueId)}`),
  resetPassword: (token) => (token ? `/reset-password?token=${segment(token)}` : '/reset-password'),
};

// A route id ("3") as a number, or null when it is not a positive whole number ("new", "abc", "-1").
export function parseId(value) {
  const text = String(value ?? '');
  return /^[1-9]\d{0,14}$/.test(text) ? Number(text) : null;
}

// The league a path is about (/leagues/3/draft -> 3), or null outside a league.
export function leagueIdFromPath(pathname) {
  const match = /^\/leagues\/([^/]+)/.exec(pathname ?? '');
  return match ? parseId(match[1]) : null;
}

// Sections that exist in every league, so switching league can keep you on the same one.
const SAME_SECTION = ['calls', 'standings', 'draft', 'stocks', 'trades', 'transactions', 'compare', 'recap', 'power-rankings', 'settings'];
// Pages about one team or stock have no twin in another league, so go to the nearest list instead.
const NEAREST_SECTION = { teams: 'standings', moves: 'trades' };

// Where the league switcher goes from the current page: /leagues/3/standings -> /leagues/7/standings,
// /leagues/3/teams/12 -> /leagues/7/standings, and anything else -> the other league's home.
export function switchLeaguePath(pathname, leagueId) {
  const match = /^\/leagues\/[^/]+\/([^/]+)/.exec(pathname ?? '');
  const section = match ? (NEAREST_SECTION[match[1]] ?? match[1]) : null;
  return SAME_SECTION.includes(section) ? `${league(leagueId)}/${section}` : paths.leagueHome(leagueId);
}
