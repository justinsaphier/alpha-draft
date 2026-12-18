import { Suspense, useEffect } from 'react';
import { Outlet, useLocation } from 'react-router';
import { useAuth } from '../../auth/useAuth.js';
import useHoldingsTape from '../../hooks/useHoldingsTape.js';
import useTheme from '../../hooks/useTheme.js';
import { LeaguesProvider } from '../../leagues/LeaguesProvider.jsx';
import { useLeagueList } from '../../leagues/useLeagueList.js';
import { readLastLeagueId } from '../../routes/lastLeague.js';
import { canOpenSettings } from '../../routes/leagueSections.js';
import { leagueIdFromPath } from '../../routes/paths.js';
import { clearReturnTo } from '../../routes/returnTo.js';
import '../../styles/shell.css';
import ErrorBoundary from '../ui/ErrorBoundary.jsx';
import { PageSkeleton } from '../ui/Skeleton.jsx';
import AppHeader from './AppHeader.jsx';
import MobileTabBar from './MobileTabBar.jsx';
import RouteFocus from './RouteFocus.jsx';
import TickerTape from './TickerTape.jsx';

// The frame around every page: the header, the holdings tape, the page itself, and on a phone the
// bottom tab bar. It is the root route's element, so pages render where <Outlet /> is.
function AppShell() {
  const { isSignedIn, token, user } = useAuth();
  return (
    <LeaguesProvider token={isSignedIn ? token : null} owner={user?.email ?? null}>
      <ShellFrame />
    </LeaguesProvider>
  );
}

function skipToContent(event) {
  event.preventDefault();
  document.getElementById('main')?.focus();
}

function ShellFrame() {
  const { isSignedIn, isAdmin, token } = useAuth();
  const { pathname } = useLocation();
  const { theme, toggle: toggleTheme } = useTheme();
  const { leagues, isLoading } = useLeagueList();

  // The league in the URL, else the one last opened (while it still exists): the switcher, the tab
  // bar and the holdings tape all point at it.
  const routeLeagueId = leagueIdFromPath(pathname);
  const lastLeagueId = readLastLeagueId();
  const lastStillThere = isLoading || leagues.some((league) => league.id === lastLeagueId);
  const contextLeagueId = routeLeagueId ?? (lastStillThere ? lastLeagueId : null);
  const contextLeague = leagues.find((league) => league.id === contextLeagueId) ?? null;
  const showSettings = canOpenSettings(contextLeague, isAdmin);
  // The section tabs show inside a league that exists (or while the list is still loading).
  const navLeagueId = routeLeagueId != null && (contextLeague != null || isLoading) ? routeLeagueId : null;
  const tape = useHoldingsTape(isSignedIn ? contextLeagueId : null, token);

  // Once a signed-in player is on a real page, the page saved for after sign-in has done its job.
  useEffect(() => {
    if (isSignedIn && pathname !== '/') clearReturnTo();
  }, [isSignedIn, pathname]);

  return (
    <div className={`app${isSignedIn ? ' app--signed-in' : ''}`}>
      <a className="skip-link" href="#main" onClick={skipToContent}>
        Skip to content
      </a>
      {isSignedIn && <TickerTape items={tape} leagueId={contextLeagueId} />}
      <AppHeader
        isSignedIn={isSignedIn}
        switcherLeagueId={contextLeagueId}
        navLeagueId={navLeagueId}
        showSettings={showSettings}
        theme={theme}
        onToggleTheme={toggleTheme}
      />
      <main id="main" className="app-main" tabIndex={-1}>
        <ErrorBoundary resetKey={pathname}>
          <Suspense
            fallback={
              <div className="page">
                <PageSkeleton />
              </div>
            }
          >
            <Outlet />
          </Suspense>
        </ErrorBoundary>
      </main>
      {isSignedIn && (
        <MobileTabBar
          leagueId={contextLeagueId}
          leagueName={contextLeague?.name}
          showSettings={showSettings}
          theme={theme}
          onToggleTheme={toggleTheme}
        />
      )}
      <RouteFocus />
    </div>
  );
}

export default AppShell;
