// The team colors to choose from, the same list as BotTeams.PLAYER_COLORS in the backend.
export const TEAM_COLORS = [
  { value: '#0ea5e9', label: 'Sky' },
  { value: '#84cc16', label: 'Lime' },
  { value: '#e879f9', label: 'Orchid' },
  { value: '#f97316', label: 'Orange' },
  { value: '#14b8a6', label: 'Teal' },
  { value: '#eab308', label: 'Yellow' },
  { value: '#ef4444', label: 'Red' },
  { value: '#6366f1', label: 'Indigo' },
  { value: '#ec4899', label: 'Pink' },
  { value: '#22c55e', label: 'Green' },
];

// The first color no team in the league is using yet.
export function firstFreeColor(teams = []) {
  const used = new Set(teams.map((team) => team.color));
  return (TEAM_COLORS.find(({ value }) => !used.has(value)) ?? TEAM_COLORS[0]).value;
}
