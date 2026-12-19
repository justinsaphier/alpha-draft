import { Link } from 'react-router';
import EmptyState from '../components/ui/EmptyState.jsx';
import { paths } from '../routes/paths.js';

// Any address the app does not know. Inside a league, leagueId is set and the way back leads to
// that league.
function NotFoundPage({ leagueId = null }) {
  return (
    <EmptyState
      as="h1"
      title="Page not found"
      action={
        <>
          <Link className="button button--primary" to={leagueId != null ? paths.leagueHome(leagueId) : paths.home()}>
            {leagueId != null ? 'Back to the league' : 'Go to your home page'}
          </Link>
          <Link className="button" to={paths.leagues()}>
            See all leagues
          </Link>
        </>
      }
    >
      There’s nothing at this address. The link may be old or mistyped.
    </EmptyState>
  );
}

export default NotFoundPage;
