import { useCallback, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router';
import { useAuth } from '../../auth/useAuth.js';
import usePendingTrades from '../../hooks/usePendingTrades.js';
import { TAB_BAR_SECTIONS, leagueSectionOf, leagueSections, prefetch } from '../../routes/leagueSections.js';
import * as pages from '../../routes/lazyPages.js';
import { leagueIdFromPath, paths } from '../../routes/paths.js';
import { useSignOut } from '../../routes/useSignOut.js';
import CountBadge from './CountBadge.jsx';
import Icon from './Icon.jsx';
import Sheet from './Sheet.jsx';

// Without a league to point at, the tab bar offers the places that need none.
const GLOBAL_TABS = [
  { id: 'leagues', label: 'Leagues', icon: 'leagues', to: paths.leagues(), page: pages.LeaguesPage },
  { id: 'stocks', label: 'Stocks', icon: 'stocks', to: paths.allStocks(), page: pages.StocksPage },
  { id: 'trophies', label: 'Trophies', icon: 'trophy', to: paths.trophies(), page: pages.TrophiesPage },
  { id: 'profile', label: 'Profile', icon: 'user', to: paths.profile(), page: pages.ProfilePage },
];

const ICONS = { home: 'home', calls: 'calls', standings: 'standings', draft: 'draft', stocks: 'stocks', trades: 'trades', compare: 'compare', settings: 'settings' };

// The phone's bottom tab bar: Home, Calls, Standings and Draft for the league you are in (or last
// opened), and More, a sheet with everything else. CSS shows it only on narrow screens.
function MobileTabBar({ leagueId, leagueName, showSettings, theme, onToggleTheme }) {
  const { pathname, key } = useLocation();
  const { isAdmin } = useAuth();
  const signOut = useSignOut();
  const pendingTrades = usePendingTrades(leagueId);
  const moreButton = useRef(null);
  // The page the sheet was opened on; following a link from it closes it by itself.
  const [openOn, setOpenOn] = useState(null);
  const moreOpen = openOn !== null && openOn === key;
  const closeMore = useCallback(() => setOpenOn(null), []);

  const sections = leagueId == null ? [] : leagueSections(showSettings);
  const inThisLeague = leagueIdFromPath(pathname) === leagueId;
  const activeSection = inThisLeague ? leagueSectionOf(pathname) : null;
  const tabs =
    leagueId == null
      ? GLOBAL_TABS.map((tab) => ({ ...tab, active: pathname === tab.to || pathname.startsWith(`${tab.to}/`) }))
      : sections.slice(0, TAB_BAR_SECTIONS).map((section) => ({
          id: section.id,
          label: section.shortLabel ?? section.label,
          icon: ICONS[section.id],
          to: section.to(leagueId),
          page: section,
          active: activeSection === section.id,
        }));
  const moreActive = moreOpen || !tabs.some((tab) => tab.active);

  return (
    <>
      <nav className="tabbar" aria-label="Main">
        <ul className="tabbar__list">
          {tabs.map((tab) => (
            <li key={tab.id}>
              <Link
                className={`tabbar__item${tab.active ? ' is-active' : ''}`}
                to={tab.to}
                aria-current={tab.active ? 'page' : undefined}
                onTouchStart={() => prefetch(tab.page)}
                onMouseEnter={() => prefetch(tab.page)}
              >
                <Icon name={tab.icon} size={22} />
                <span className="tabbar__label">{tab.label}</span>
              </Link>
            </li>
          ))}
          <li>
            <button
              ref={moreButton}
              type="button"
              className={`tabbar__item${moreActive ? ' is-active' : ''}`}
              aria-haspopup="dialog"
              aria-expanded={moreOpen}
              onClick={() => setOpenOn(moreOpen ? null : key)}
            >
              <Icon name="more" size={22} />
              <span className="tabbar__label">More</span>
              <CountBadge count={pendingTrades} label="trade offers to answer" />
            </button>
          </li>
        </ul>
      </nav>

      {moreOpen && (
        <Sheet title="More" onClose={closeMore} returnFocusTo={moreButton}>
          {sections.length > TAB_BAR_SECTIONS && (
            <SheetGroup title={leagueName ?? 'This league'}>
              {sections.slice(TAB_BAR_SECTIONS).map((section) => (
                <SheetLink
                  key={section.id}
                  to={section.to(leagueId)}
                  icon={ICONS[section.id]}
                  label={section.label}
                  count={section.id === 'trades' ? pendingTrades : 0}
                  current={activeSection === section.id}
                />
              ))}
            </SheetGroup>
          )}
          <SheetGroup title="Leagues">
            <SheetLink to={paths.leagues()} icon="leagues" label="All leagues" current={pathname === paths.leagues()} />
            <SheetLink to={paths.newLeague()} icon="plus" label="Create a league" current={pathname === paths.newLeague()} />
          </SheetGroup>
          <SheetGroup title="You">
            <SheetLink to={paths.profile()} icon="user" label="Profile" current={pathname === paths.profile()} />
            <SheetLink to={paths.trophies()} icon="trophy" label="Trophy room" current={pathname === paths.trophies()} />
            <SheetLink to={paths.allStocks()} icon="stocks" label="Stock pool" current={pathname === paths.allStocks()} />
            {isAdmin && <SheetLink to={paths.admin()} icon="admin" label="Site admin" current={pathname === paths.admin()} />}
            <li>
              <button type="button" className="sheet__item" onClick={onToggleTheme}>
                <Icon name="theme" /> {theme === 'dark' ? 'Light theme' : 'Dark theme'}
              </button>
            </li>
            <li>
              <button type="button" className="sheet__item" onClick={signOut}>
                <Icon name="signOut" /> Sign out
              </button>
            </li>
          </SheetGroup>
        </Sheet>
      )}
    </>
  );
}

function SheetGroup({ title, children }) {
  return (
    <section className="sheet__group">
      <h3 className="sheet__group-title">{title}</h3>
      <ul className="sheet__list">{children}</ul>
    </section>
  );
}

function SheetLink({ to, icon, label, current, count = 0 }) {
  return (
    <li>
      <Link className={`sheet__item${current ? ' is-current' : ''}`} to={to} aria-current={current ? 'page' : undefined}>
        <Icon name={icon} /> {label}
        <CountBadge count={count} label="offers to answer" />
      </Link>
    </li>
  );
}

export default MobileTabBar;
