import { useState } from 'react';
import './App.css';
import AuthPanel from './components/auth/AuthPanel.jsx';
import ResetPasswordForm from './components/auth/ResetPasswordForm.jsx';
import NavTabs from './components/NavTabs.jsx';
import BrandMark from './components/layout/BrandMark.jsx';
import Landing from './components/layout/Landing.jsx';
import MarketStatus from './components/layout/MarketStatus.jsx';
import ThemeToggle from './components/layout/ThemeToggle.jsx';
import TickerTape from './components/layout/TickerTape.jsx';
import { AuthProvider } from './auth/AuthContext.jsx';
import { useAuth } from './auth/useAuth.js';
import useHoldingsTape from './hooks/useHoldingsTape.js';
import useLeagues from './hooks/useLeagues.js';
import useTheme from './hooks/useTheme.js';
import AdminPage from './pages/AdminPage.jsx';
import CallsPage from './pages/CallsPage.jsx';
import ComparePage from './pages/ComparePage.jsx';
import DashboardPage from './pages/DashboardPage.jsx';
import DraftPage from './pages/DraftPage.jsx';
import LeaderboardPage from './pages/LeaderboardPage.jsx';
import LeaguesPage from './pages/LeaguesPage.jsx';
import ProfilePage from './pages/ProfilePage.jsx';
import StocksPage from './pages/StocksPage.jsx';
import TrophiesPage from './pages/TrophiesPage.jsx';

// Pages that show one league; they need a league to be chosen.
const LEAGUE_VIEWS = ['dashboard', 'calls', 'leaderboard', 'draft', 'compare'];

// The emailed reset link opens the app with ?reset=<token>.
function readResetToken() {
  try {
    return new URLSearchParams(window.location.search).get('reset');
  } catch {
    return null;
  }
}

function clearResetToken() {
  try {
    window.history.replaceState(null, '', window.location.pathname);
  } catch {
    // Not in a browser with history: nothing to clear.
  }
}

// The signed-in shell: the header with the account, the league picker and section tabs, and the chosen page.
function Shell() {
  const { isSignedIn, isAdmin, token, signOut } = useAuth();
  const [chosenView, setView] = useState('dashboard');
  // The player whose profile is open; null means your own.
  const [profileUserId, setProfileUserId] = useState(null);
  const [resetToken, setResetToken] = useState(readResetToken);
  const { leagues, leagueId, isLoading, chooseLeague, reload } = useLeagues(isSignedIn ? token : null, signOut);
  const { theme, toggle: toggleTheme } = useTheme();
  const tape = useHoldingsTape(isSignedIn ? leagueId : null, token);
  // A non-admin never sees the admin page, even if it was the last tab chosen (for example before sign-out).
  const view = chosenView === 'admin' && !isAdmin ? 'dashboard' : chosenView;

  function changeView(next) {
    if (next === 'profile') setProfileUserId(null);
    setView(next);
  }

  function openProfile(userId) {
    setProfileUserId(userId);
    setView('profile');
  }

  function openLeague(id) {
    chooseLeague(id);
    setView('dashboard');
  }

  const props = { leagueId, token, onUnauthorized: signOut, onOpenProfile: openProfile };
  const needsLeague = LEAGUE_VIEWS.includes(view) && leagueId == null;

  return (
    <div className="app">
      <header className="app-header">
        <div className="app-header__left">
          <BrandMark />
          <MarketStatus />
        </div>
        <div className="app-header__right">
          <ThemeToggle theme={theme} onToggle={toggleTheme} />
          {isSignedIn && <AuthPanel onOpenProfile={() => changeView('profile')} />}
        </div>
      </header>

      {isSignedIn && <TickerTape items={tape} />}

      {isSignedIn && (
        <NavTabs
          view={view}
          isAdmin={isAdmin}
          onChange={changeView}
          leagues={leagues}
          leagueId={leagueId}
          onChooseLeague={chooseLeague}
        />
      )}

      {resetToken && !isSignedIn && (
        <main className="page">
          <ResetPasswordForm
            resetToken={resetToken}
            onDone={() => {
              clearResetToken();
              setResetToken(null);
            }}
          />
        </main>
      )}

      {isSignedIn ? (
        <main className="page" key={`${token}-${leagueId}`}>
          {needsLeague && !isLoading && (
            <section className="panel empty-state">
              <h2>No league yet</h2>
              <p className="muted">
                {isAdmin ? 'Create the first league on the Admin tab.' : 'There are no leagues yet. Check back once the admin has created one.'}
              </p>
            </section>
          )}
          {!needsLeague && (
            <>
              {view === 'dashboard' && <DashboardPage {...props} />}
              {view === 'calls' && <CallsPage {...props} />}
              {view === 'leaderboard' && <LeaderboardPage {...props} />}
              {view === 'draft' && <DraftPage {...props} />}
              {view === 'compare' && <ComparePage {...props} />}
            </>
          )}
          {view === 'pool' && <StocksPage leagueId={leagueId} />}
          {view === 'leagues' && (
            <LeaguesPage leagues={leagues} currentId={leagueId} token={token} onOpen={openLeague} onChanged={() => reload()} />
          )}
          {view === 'trophies' && <TrophiesPage token={token} onUnauthorized={signOut} onOpenProfile={openProfile} />}
          {view === 'profile' && (
            <ProfilePage
              key={profileUserId ?? 'me'}
              userId={profileUserId}
              token={token}
              onUnauthorized={signOut}
              onBack={() => setView('leaderboard')}
            />
          )}
          {view === 'admin' && isAdmin && (
            <AdminPage
              leagueId={leagueId}
              token={token}
              onUnauthorized={signOut}
              onLeaguesChanged={(id) => reload(id ?? undefined)}
            />
          )}
        </main>
      ) : (
        !resetToken && <Landing />
      )}
    </div>
  );
}

function App() {
  return (
    <AuthProvider>
      <Shell />
    </AuthProvider>
  );
}

export default App;
