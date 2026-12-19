import { Link, useLocation } from 'react-router';
import { LiveBadge } from '../../live/index.js';
import { paths } from '../../routes/paths.js';
import AccountMenu from './AccountMenu.jsx';
import BrandMark from './BrandMark.jsx';
import LeagueNav from './LeagueNav.jsx';
import LeagueSwitcher from './LeagueSwitcher.jsx';
import MarketStatus from './MarketStatus.jsx';
import NotificationBell from './NotificationBell.jsx';
import ServerStatusBanner from './ServerStatusBanner.jsx';
import ThemeToggle from './ThemeToggle.jsx';

// The sticky header: the brand (home), the league switcher, the market clock (with the live-price
// badge once signed in: LIVE while prices stream every second), the theme, the news bell and the
// account menu, then the league's section tabs when you are inside a league, then the
// "waking up the server" strip when it is needed.
function AppHeader({ isSignedIn, switcherLeagueId, navLeagueId, showSettings, theme, onToggleTheme }) {
  const { pathname } = useLocation();
  return (
    <header className="app-header">
      <div className="app-header__bar">
        <Link to={paths.home()} className="app-header__brand" aria-label="Alpha Draft home">
          <BrandMark />
        </Link>
        {isSignedIn && <LeagueSwitcher leagueId={switcherLeagueId} />}
        <div className="app-header__end">
          <MarketStatus />
          {isSignedIn && <LiveBadge className="app-header__live" />}
          <ThemeToggle theme={theme} onToggle={onToggleTheme} />
          {isSignedIn && <NotificationBell />}
          {isSignedIn && <AccountMenu theme={theme} onToggleTheme={onToggleTheme} />}
          {!isSignedIn && pathname !== paths.home() && (
            <Link className="button button--primary button--small app-header__signin" to={paths.home()}>
              Sign in
            </Link>
          )}
        </div>
      </div>
      {navLeagueId != null && <LeagueNav leagueId={navLeagueId} showSettings={showSettings} />}
      <ServerStatusBanner />
    </header>
  );
}

export default AppHeader;
