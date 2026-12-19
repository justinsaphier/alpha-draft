import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';
import EmptyState from '../ui/EmptyState.jsx';
import ErrorState from '../ui/ErrorState.jsx';

// Why a recap or ranking cannot be shown: members only, or a load that failed.
function InsightsProblem({ leagueId, title, error, status, onRetry }) {
  if (status === 403) {
    return (
      <EmptyState
        as="h1"
        title="For league members"
        action={
          <Link className="button button--primary" to={paths.leagueHome(leagueId)}>
            Go to the league
          </Link>
        }
      >
        {error}
      </EmptyState>
    );
  }
  return <ErrorState as="h1" title={title} message={error} onRetry={onRetry} />;
}

export default InsightsProblem;
