import { useState } from 'react';
import './App.css';
import AuthPanel from './components/auth/AuthPanel.jsx';
import ResetPasswordForm from './components/auth/ResetPasswordForm.jsx';
import NavTabs from './components/NavTabs.jsx';
import { AuthProvider, useAuth } from './auth/AuthContext.jsx';
import useLeagues from './hooks/useLeagues.js';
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
        <div className="brand">
          <span className="brand__mark" aria-hidden="true">α</span>
          <span className="brand__name">Alpha Draft</span>
        </div>
        <AuthPanel onOpenProfile={() => changeView('profile')} />
      </header>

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
            <section className="panel">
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
        !resetToken && (
          <main className="page">
            <section className="welcome">
              <h1>Alpha Draft</h1>
              <p>Draft a roster of S&amp;P 500 stocks, make monthly long and short calls, and climb the league table.</p>
              <p>Sign in or create an account to join.</p>
            </section>
          </main>
        )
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
