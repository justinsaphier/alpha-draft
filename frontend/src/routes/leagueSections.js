import * as pages from './lazyPages.js';
import { parseId, paths } from './paths.js';

// A league's sections in nav order. On a desktop they are the tabs under the header; on a phone the
// first four sit in the bottom tab bar and the rest are under "More". preload fetches the page's
// code early (on hover or focus of its link).
export const LEAGUE_SECTIONS = [
  { id: 'home', label: 'Home', to: paths.leagueHome, preload: pages.DashboardPage.preload },
  { id: 'calls', label: 'My calls', shortLabel: 'Calls', to: paths.calls, preload: pages.CallsPage.preload },
  { id: 'standings', label: 'Standings', to: paths.standings, preload: pages.LeaderboardPage.preload },
  { id: 'draft', label: 'Draft', to: paths.draft, preload: pages.DraftPage.preload },
  { id: 'stocks', label: 'Stocks', to: paths.stocks, preload: pages.StocksPage.preload },
  { id: 'trades', label: 'Trades', to: paths.trades, preload: pages.TradesPage.preload },
  { id: 'compare', label: 'Compare', to: paths.compare, preload: pages.ComparePage.preload },
  { id: 'settings', label: 'Settings', to: paths.leagueSettings, membersOnly: true, preload: pages.LeagueSettingsPage.preload },
];

// How many sections the phone's bottom tab bar shows before "More".
export const TAB_BAR_SECTIONS = 4;

// Fetches a page's code when its link is hovered or focused, so the click feels instant.
// Takes anything with a preload function: a section above, or a page from lazyPages.js.
export function prefetch(target) {
  target?.preload?.().catch(() => {
    // The click itself will try again, and show the error page if it really fails.
  });
}

// Who may run a league: its commissioner (the backend flags it with canManage) and the site admin.
export function canManageLeague(league, isAdmin) {
  return Boolean(isAdmin || league?.canManage);
}

// Who finds something in a league's settings: its players (their own team) and whoever runs it.
export function canOpenSettings(league, isAdmin) {
  return canManageLeague(league, isAdmin) || league?.myStatus === 'ACCEPTED';
}

export function leagueSections(showSettings) {
  return LEAGUE_SECTIONS.filter((section) => !section.membersOnly || showSettings);
}

// Which section a path is in: /leagues/3 -> 'home', /leagues/3/teams/9 -> 'standings' (a team is
// reached from the standings), /leagues/3/stocks/AAPL -> 'stocks'. Null outside a league.
export function leagueSectionOf(pathname) {
  const match = /^\/leagues\/([^/]+)(?:\/([^/]+))?/.exec(pathname ?? '');
  if (!match || parseId(match[1]) == null) return null;
  const part = match[2];
  if (!part) return 'home';
  if (part === 'teams') return 'standings';
  if (part === 'moves' || part === 'transactions') return 'trades';
  if (part === 'recap') return 'home';
  if (part === 'power-rankings') return 'standings';
  return LEAGUE_SECTIONS.some((section) => section.id === part) ? part : null;
}
