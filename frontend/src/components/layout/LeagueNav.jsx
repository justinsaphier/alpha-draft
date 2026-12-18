import { Link, useLocation } from 'react-router';
import { leagueSectionOf, leagueSections, prefetch } from '../../routes/leagueSections.js';

// The league's sections as tabs under the header (desktop and tablet; phones use the tab bar).
function LeagueNav({ leagueId, showSettings }) {
  const { pathname } = useLocation();
  const active = leagueSectionOf(pathname);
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
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}

export default LeagueNav;
