import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, Outlet, useParams } from 'react-router';
import { useAuth } from '../auth/useAuth.js';
import EmptyState from '../components/ui/EmptyState.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import { useLeagueList } from '../leagues/useLeagueList.js';
import { forgetLeague, rememberLeague } from './lastLeague.js';
import { canManageLeague } from './leagueSections.js';
import { parseId, paths } from './paths.js';
import { usePageTitle } from './usePageTitle.js';

// The frame for every page under /leagues/:leagueId. It reads the league from the URL, remembers it
// as the last league opened, and hands the pages what they need (see useLeagueContext). An id that
// is not a league gets a friendly "not found" page instead of a failed request.
function LeagueLayout() {
  const { leagueId: rawId } = useParams();
  const leagueId = parseId(rawId);
  const { token, isAdmin, expireSession } = useAuth();
  const { leagues, isLoading, error, reload } = useLeagueList();
  const league = leagueId == null ? null : (leagues.find((l) => l.id === leagueId) ?? null);

  // The list may be older than a league created since, so it is loaded once more before giving up.
  const listMisses = leagueId != null && !isLoading && !error && league == null;
  const [checkedId, setCheckedId] = useState(null);
  const recheckedFor = useRef(null);
  useEffect(() => {
    if (!listMisses || recheckedFor.current === leagueId) return;
    recheckedFor.current = leagueId;
    reload().finally(() => setCheckedId(leagueId));
  }, [listMisses, leagueId, reload]);
  const notFound = leagueId == null || (listMisses && checkedId === leagueId);

  useEffect(() => {
    if (league) rememberLeague(league.id);
  }, [league]);
  useEffect(() => {
    if (notFound && leagueId != null) forgetLeague(leagueId);
  }, [notFound, leagueId]);

  const canManage = canManageLeague(league, isAdmin);
  const context = useMemo(
    () => ({ leagueId, league, token, onUnauthorized: expireSession, canManage, reloadLeagues: reload }),
    [leagueId, league, token, expireSession, canManage, reload],
  );

  if (notFound) {
    return <LeagueNotFound />;
  }
  if (listMisses) {
    return (
      <div className="page">
        <PageSkeleton />
      </div>
    );
  }
  return <Outlet context={context} />;
}

function LeagueNotFound() {
  usePageTitle('League not found');
  return (
    <div className="page">
      <EmptyState
        as="h1"
        title="We couldn’t find that league"
        action={
          <>
            <Link className="button button--primary" to={paths.leagues()}>
              See all leagues
            </Link>
            <Link className="button" to={paths.home()}>
              Go to your home page
            </Link>
          </>
        }
      >
        It may have been deleted, or the link may be mistyped.
      </EmptyState>
    </div>
  );
}

export default LeagueLayout;
