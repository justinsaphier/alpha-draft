// Plain words for where a league is in its season.
export const LEAGUE_STATUS_LABELS = {
  REGISTRATION: 'Sign-ups open',
  DRAFTING: 'Drafting',
  PRESEASON: 'Draft complete',
  IN_SEASON: 'In season',
  COMPLETE: 'Season complete',
};

export function leagueStatusLabel(status) {
  return LEAGUE_STATUS_LABELS[status] ?? status ?? '';
}

// The leagues that belong in "My leagues": the ones you play in, then the ones you have asked to
// join. Each group keeps the server's order.
export function myLeagues(leagues) {
  const list = leagues ?? [];
  return [...list.filter((l) => l.myStatus === 'ACCEPTED'), ...list.filter((l) => l.myStatus === 'PENDING')];
}

// The first league you play in, for sending a player somewhere useful when nothing is remembered.
export function firstLeagueYouPlayIn(leagues) {
  return (leagues ?? []).find((l) => l.myStatus === 'ACCEPTED')?.id ?? null;
}
