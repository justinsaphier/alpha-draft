// The app's sections. The first group is about the league chosen in the picker; Admin only appears for admins.
export const VIEWS = [
  { id: 'dashboard', label: 'Dashboard' },
  { id: 'calls', label: 'My calls' },
  { id: 'leaderboard', label: 'Leaderboard' },
  { id: 'draft', label: 'Draft room' },
  { id: 'pool', label: 'Stock pool' },
  { id: 'compare', label: 'Compare' },
  { id: 'leagues', label: 'Leagues' },
  { id: 'trophies', label: 'Trophies' },
  { id: 'profile', label: 'Profile' },
];

const ADMIN_VIEW = { id: 'admin', label: 'Admin' };

function NavTabs({ view, isAdmin, onChange, leagues = [], leagueId = null, onChooseLeague }) {
  const items = isAdmin ? [...VIEWS, ADMIN_VIEW] : VIEWS;
  return (
    <div className="nav-bar">
      {leagues.length > 0 && onChooseLeague && (
        <label className="league-picker">
          <span className="league-picker__label">League</span>
          <select value={leagueId ?? ''} onChange={(e) => onChooseLeague(Number(e.target.value))}>
            {leagues.map((l) => (
              <option key={l.id} value={l.id}>
                {l.name}
              </option>
            ))}
          </select>
        </label>
      )}
      <nav className="nav-tabs" aria-label="Sections">
        {items.map((item) => (
          <button
            key={item.id}
            type="button"
            className={`nav-tab ${view === item.id ? 'is-active' : ''}`}
            aria-current={view === item.id ? 'page' : undefined}
            onClick={() => onChange(item.id)}
          >
            {item.label}
          </button>
        ))}
      </nav>
    </div>
  );
}

export default NavTabs;
