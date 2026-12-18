import { Navigate, Route, Routes, useLocation, useNavigate, useParams, useSearchParams } from 'react-router';
import { useAuth } from '../auth/useAuth.js';
import AppShell from '../components/layout/AppShell.jsx';
import ErrorState from '../components/ui/ErrorState.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import { pickLeague } from '../hooks/useLeagues.js';
import { useLeagueList } from '../leagues/useLeagueList.js';
import JoinLeaguePage from '../pages/JoinLeaguePage.jsx';
import NotFoundPage from '../pages/NotFoundPage.jsx';
import ResetPasswordPage from '../pages/ResetPasswordPage.jsx';
import UnsubscribePage from '../pages/UnsubscribePage.jsx';
import { RequireAdmin, RequireAuth } from './guards.jsx';
import HomeRoute from './HomeRoute.jsx';
import { forgetLeague, readLastLeagueId } from './lastLeague.js';
import * as pages from './lazyPages.js';
import LeagueLayout from './LeagueLayout.jsx';
import { parseId, paths } from './paths.js';
import { LeagueScreen, Screen } from './Screen.jsx';

// Every URL in the app. Build links with paths.js, never by hand.
//
//   /                          landing page, or your home league once signed in
//   /leagues                   all leagues            /leagues/new        create a league
//   /leagues/:id               league home            /leagues/:id/calls  your calls
//   /leagues/:id/standings     standings              /leagues/:id/draft  draft room
//   /leagues/:id/stocks        stock pool + owners    /leagues/:id/stocks/:ticker  one stock
//   /leagues/:id/teams/:teamId one team               /leagues/:id/compare        two teams
//   /leagues/:id/trades        trade center           /leagues/:id/trades/new?with=<teamId>  offer a trade
//   /leagues/:id/moves?add=<ticker>  add/drop a free agent   /leagues/:id/transactions  league moves log
//   /leagues/:id/recap[/:month]  monthly recap       /leagues/:id/power-rankings  power rankings
//   /leagues/:id/settings      league settings
//   /join/:inviteCode          invite link (works signed out)
//   /how-to-play               the rules (works signed out)
//   /trophies  /profile  /users/:userId  /stocks  /stocks/:ticker  /admin  /reset-password?token=…
function AppRoutes() {
  return (
    <Routes>
      <Route element={<AppShell />}>
        <Route index element={<HomeRoute />} />
        <Route
          path="reset-password"
          element={
            <Screen title="Reset your password">
              <ResetPasswordPage />
            </Screen>
          }
        />
        <Route
          path="unsubscribe"
          element={
            <Screen title="Email settings">
              <UnsubscribePage />
            </Screen>
          }
        />
        <Route
          path="how-to-play"
          element={
            <Screen title="How to play">
              <pages.HowToPlayPage />
            </Screen>
          }
        />
        <Route
          path="join/:inviteCode"
          element={
            <Screen title="Join a league">
              <JoinLeaguePage />
            </Screen>
          }
        />

        <Route element={<RequireAuth />}>
          <Route
            path="leagues"
            element={
              <Screen title="Leagues">
                <LeaguesRoute />
              </Screen>
            }
          />
          <Route
            path="leagues/new"
            element={
              <Screen title="Create a league">
                <pages.CreateLeaguePage />
              </Screen>
            }
          />
          <Route path="leagues/:leagueId" element={<LeagueLayout />}>
            <Route index element={<LeagueScreen page={pages.DashboardPage} />} />
            <Route path="calls" element={<LeagueScreen page={pages.CallsPage} title="My calls" />} />
            <Route path="standings" element={<LeagueScreen page={pages.LeaderboardPage} title="Standings" />} />
            <Route path="draft" element={<LeagueScreen page={pages.DraftPage} title="Draft room" />} />
            <Route path="stocks" element={<LeagueScreen page={pages.StocksPage} title="Stocks" />} />
            <Route path="stocks/:ticker" element={<LeagueScreen page={pages.StockDetailPage} title={stockTitle} />} />
            <Route path="teams/:teamId" element={<LeagueScreen page={pages.TeamPage} title="Team" />} />
            <Route path="trades" element={<LeagueScreen page={pages.TradesPage} title="Trades" />} />
            <Route path="trades/new" element={<LeagueScreen page={pages.ProposeTradePage} title="Propose a trade" />} />
            <Route path="moves" element={<LeagueScreen page={pages.MovesPage} title="Add / drop" />} />
            <Route path="transactions" element={<LeagueScreen page={pages.TransactionsPage} title="Transactions" />} />
            <Route path="recap" element={<LeagueScreen page={pages.RecapPage} title="Monthly recap" />} />
            <Route path="recap/:month" element={<LeagueScreen page={pages.RecapPage} title="Monthly recap" />} />
            <Route path="power-rankings" element={<LeagueScreen page={pages.PowerRankingsPage} title="Power rankings" />} />
            <Route path="compare" element={<LeagueScreen page={pages.ComparePage} title="Compare teams" />} />
            <Route path="settings" element={<LeagueScreen page={pages.LeagueSettingsPage} title="League settings" />} />
            <Route path="*" element={<LeagueScreen page={NotFoundPage} title="Page not found" />} />
          </Route>
          <Route
            path="trophies"
            element={
              <Screen title="Trophy room">
                <TrophiesRoute />
              </Screen>
            }
          />
          <Route
            path="profile"
            element={
              <Screen title="Your profile">
                <ProfileRoute />
              </Screen>
            }
          />
          <Route
            path="users/:userId"
            element={
              <Screen title="Player profile">
                <PlayerRoute />
              </Screen>
            }
          />
          <Route
            path="stocks"
            element={
              <Screen title="Stock pool">
                <pages.StocksPage />
              </Screen>
            }
          />
          <Route
            path="stocks/:ticker"
            element={
              <Screen title={stockTitle}>
                <pages.StockDetailPage />
              </Screen>
            }
          />
          <Route element={<RequireAdmin />}>
            <Route
              path="admin"
              element={
                <Screen title="Site admin">
                  <AdminRoute />
                </Screen>
              }
            />
          </Route>
        </Route>

        <Route
          path="*"
          element={
            <Screen title="Page not found">
              <NotFoundPage />
            </Screen>
          }
        />
      </Route>
    </Routes>
  );
}

const stockTitle = (params) => params.ticker?.toUpperCase();

// The pages below were written before there were URLs; these adapters hand them what they need.

function LeaguesRoute() {
  const { token } = useAuth();
  const { leagues, isLoading, error, reload } = useLeagueList();
  if (isLoading) {
    return <PageSkeleton label="Loading the leagues…" />;
  }
  if (error && leagues.length === 0) {
    return <ErrorState as="h1" title="Could not load the leagues" message={error} onRetry={reload} />;
  }
  return <pages.LeaguesPage leagues={leagues} currentId={readLastLeagueId()} token={token} onChanged={reload} />;
}

function TrophiesRoute() {
  const { token, expireSession } = useAuth();
  return <pages.TrophiesPage token={token} onUnauthorized={expireSession} />;
}

function ProfileRoute() {
  const { token, user, expireSession } = useAuth();
  // Keyed by player, not token: a password change issues a new token and must not reload the page.
  return <pages.ProfilePage key={user?.email} token={token} onUnauthorized={expireSession} />;
}

// Another player's profile. Your own id goes to your own (editable) profile instead.
function PlayerRoute() {
  const userId = parseId(useParams().userId);
  const { token, userId: myId, expireSession } = useAuth();
  const navigate = useNavigate();
  const { key } = useLocation();
  if (userId == null) {
    return <NotFoundPage />;
  }
  if (myId != null && String(userId) === String(myId)) {
    return <Navigate to={paths.profile()} replace />;
  }
  // Back returns to the page the player came from; a profile opened from a shared link goes home.
  const goBack = () => (key === 'default' ? navigate(paths.home()) : navigate(-1));
  return <pages.ProfilePage key={userId} userId={userId} token={token} onUnauthorized={expireSession} onBack={goBack} />;
}

// The admin console runs one league at a time: ?league=<id>, else the league last opened.
function AdminRoute() {
  const { token, expireSession } = useAuth();
  const { leagues, isLoading, reload } = useLeagueList();
  const [params, setParams] = useSearchParams();
  if (isLoading) {
    return <PageSkeleton label="Loading the admin console…" />;
  }
  const leagueId = pickLeague(leagues, parseId(params.get('league')) ?? readLastLeagueId());
  const choose = (id) => setParams(id == null ? {} : { league: String(id) }, { replace: true });

  // After a league is created (id) or deleted (null), reload the list everyone shares.
  async function onLeaguesChanged(id) {
    if (id == null) forgetLeague(leagueId);
    await reload();
    choose(id);
  }

  return (
    <>
      {leagues.length > 1 && (
        <div className="admin-picker">
          <label className="field-inline">
            League
            <select value={leagueId ?? ''} onChange={(event) => choose(Number(event.target.value))}>
              {leagues.map((league) => (
                <option key={league.id} value={league.id}>
                  {league.name}
                </option>
              ))}
            </select>
          </label>
        </div>
      )}
      <pages.AdminPage leagueId={leagueId} token={token} onUnauthorized={expireSession} onLeaguesChanged={onLeaguesChanged} />
    </>
  );
}

export default AppRoutes;
