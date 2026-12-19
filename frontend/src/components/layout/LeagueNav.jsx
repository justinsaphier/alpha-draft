import { Link, useLocation } from 'react-router';
import usePendingTrades from '../../hooks/usePendingTrades.js';
import { leagueSectionOf, leagueSections, prefetch } from '../../routes/leagueSections.js';
import CountBadge from './CountBadge.jsx';

// The league's sections as tabs under the header (desktop and tablet; phones use the tab bar).
function LeagueNav({ leagueId, showSettings }) {
  const { pathname } = useLocation();
  const active = leagueSectionOf(pathname);
  const pendingTrades = usePendingTrades(leagueId);
  return (
    <nav className="league-nav" aria-label="League">
      <ul className="league-nav__list">
        {leagueSections(showSettings).map((section) => {
          const isActive = active === section.id;
          return (
            <li key={section.id}>
              <Link
                className={`league-nav__link${isActive ? ' is-active' : ''}`}
                to={section.to(leagueId)}
                aria-current={isActive ? 'page' : undefined}
                onMouseEnter={() => prefetch(section)}
                onFocus={() => prefetch(section)}
              >
                {section.label}
                {section.id === 'trades' && <CountBadge count={pendingTrades} label="offers to answer" />}
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}

export default LeagueNav;
