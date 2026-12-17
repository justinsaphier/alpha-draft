import { Link } from 'react-router';
import ComingSoon from '../components/ui/ComingSoon.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import { useLeagueContext } from '../routes/useLeagueContext.js';
import { paths } from '../routes/paths.js';

// /leagues/:leagueId/settings. Placeholder until commissioners can run their own league (phase 2).
// Today the site admin changes settings in the admin console.
function LeagueSettingsPage({ leagueId }) {
  const { league, canManage } = useLeagueContext();

  if (!canManage) {
    return (
      <EmptyState
        as="h1"
        title="Only the commissioner can change settings"
        action={
          <Link className="button" to={paths.leagueHome(leagueId)}>
            Back to the league
          </Link>
        }
      >
        Ask whoever runs {league?.name ?? 'this league'} if something needs to change.
      </EmptyState>
    );
  }

  return (
    <ComingSoon
      eyebrow={league?.name}
      title="League settings"
      backTo={paths.leagueHome(leagueId)}
      backLabel="Back to the league"
      actions={
        <Link className="button button--primary" to={paths.admin(leagueId)}>
          Open the admin console
        </Link>
      }
    >
      <p>
        The league’s name, size, draft day, season and join requests are moving here. Until then, manage them in
        the admin console.
      </p>
    </ComingSoon>
  );
}

export default LeagueSettingsPage;
