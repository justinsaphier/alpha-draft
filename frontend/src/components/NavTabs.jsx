import {
  ArrowLeftRight,
  Award,
  Gauge,
  LayoutGrid,
  ListChecks,
  Shield,
  Trophy,
  UserRound,
  Users,
  Wallet,
} from 'lucide-react';

// The app's sections. The first group is about the league chosen in the picker; Admin only appears for admins.
export const VIEWS = [
  { id: 'dashboard', label: 'Dashboard', icon: Gauge },
  { id: 'calls', label: 'My calls', icon: ListChecks },
  { id: 'leaderboard', label: 'Leaderboard', icon: Trophy },
  { id: 'draft', label: 'Draft room', icon: LayoutGrid },
  { id: 'pool', label: 'Stock pool', icon: Wallet },
  { id: 'compare', label: 'Compare', icon: ArrowLeftRight },
  { id: 'leagues', label: 'Leagues', icon: Users },
  { id: 'trophies', label: 'Trophies', icon: Award },
  { id: 'profile', label: 'Profile', icon: UserRound },
];

const ADMIN_VIEW = { id: 'admin', label: 'Admin', icon: Shield };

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
            {item.icon && <item.icon size={15} aria-hidden="true" />}
            {item.label}
          </button>
        ))}
      </nav>
    </div>
  );
}

export default NavTabs;
