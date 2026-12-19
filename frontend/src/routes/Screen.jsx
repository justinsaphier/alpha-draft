import { Suspense } from 'react';
import { useParams } from 'react-router';
import { useAuth } from '../auth/useAuth.js';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import { useLeagueContext } from './useLeagueContext.js';
import { usePageTitle } from './usePageTitle.js';

// The frame around one page: the page width and padding, the browser tab title, and a skeleton
// while the page's code loads. title may be a function of the route params.
export function Screen({ title, children }) {
  const params = useParams();
  usePageTitle(typeof title === 'function' ? title(params) : title);
  return (
    <div className="page">
      <Suspense fallback={<PageSkeleton />}>{children}</Suspense>
    </div>
  );
}

// The same for a page inside a league. The page gets leagueId, token and onUnauthorized as props
// (today's pages take those), and the tab title ends with the league's name. The page is keyed by
// league and player, so switching either always starts it fresh. A refreshed token for the same
// player only re-runs the page's requests: no remount, no lost selection.
export function LeagueScreen({ page: Page, title }) {
  const { leagueId, league, token, onUnauthorized } = useLeagueContext();
  const { user } = useAuth();
  const params = useParams();
  usePageTitle(typeof title === 'function' ? title(params) : title, league?.name);
  return (
    <div className="page">
      <Suspense fallback={<PageSkeleton />}>
        <Page key={`${leagueId}:${user?.email ?? ''}`} leagueId={leagueId} token={token} onUnauthorized={onUnauthorized} />
      </Suspense>
    </div>
  );
}
