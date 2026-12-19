import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';
import EmptyState from '../ui/EmptyState.jsx';
import ErrorState from '../ui/ErrorState.jsx';

// A trade screen that could not load. Someone outside the league (403) is told so; trying again would
// not help them. status and message come from useTradeData.
function LoadFailed({ leagueId, title, status, message, onRetry }) {
  if (status === 403) {
    return (
      <EmptyState
        as="h1"
        title="Trades are for league members"
        action={
          <Link className="button" to={paths.leagueHome(leagueId)}>
            Go to the league
          </Link>
        }
      >
        Only players in this league can see its trades and roster moves.
      </EmptyState>
    );
  }
  return <ErrorState as="h1" title={title} message={message} onRetry={onRetry} />;
}

export default LoadFailed;
