import { Navigate, useSearchParams } from 'react-router';
import { useAuth } from '../auth/useAuth.js';
import Landing from '../components/layout/Landing.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import { firstLeagueYouPlayIn } from '../leagues/status.js';
import { useLeagueList } from '../leagues/useLeagueList.js';
import { readLastLeagueId } from './lastLeague.js';
import { paths } from './paths.js';
import { peekReturnTo } from './returnTo.js';
import { usePageTitle } from './usePageTitle.js';

// "/": the landing page for visitors. A signed-in player goes on to the page they were sent to
// sign in from, else the league they last opened, else the first league they play in, else the
// league list. The password-reset link once used "/?reset=<token>", so that still works.
function HomeRoute() {
  const { isSignedIn } = useAuth();
  const [params] = useSearchParams();
  const { leagues, isLoading } = useLeagueList();
  usePageTitle();

  const resetToken = params.get('reset');
  if (resetToken) {
    return <Navigate to={paths.resetPassword(resetToken)} replace />;
  }
  if (!isSignedIn) {
    return <Landing />;
  }

  const lastLeague = readLastLeagueId();
  const returnTo = peekReturnTo();
  if (returnTo) {
    return <Navigate to={returnTo} replace />;
  }
  if (lastLeague != null) {
    return <Navigate to={paths.leagueHome(lastLeague)} replace />;
  }
  if (isLoading) {
    return (
      <div className="page">
        <PageSkeleton label="Opening your league…" />
      </div>
    );
  }
  const mine = firstLeagueYouPlayIn(leagues);
  return <Navigate to={mine != null ? paths.leagueHome(mine) : paths.leagues()} replace />;
}

export default HomeRoute;
