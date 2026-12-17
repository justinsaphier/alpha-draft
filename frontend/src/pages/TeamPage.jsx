import { Link, useParams } from 'react-router';
import ComingSoon from '../components/ui/ComingSoon.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import ErrorState from '../components/ui/ErrorState.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import useLeague from '../hooks/useLeague.js';
import { parseId, paths } from '../routes/paths.js';
import { fmtPts } from '../utils/points.js';

// /leagues/:leagueId/teams/:teamId. Placeholder until team pages are built (phase 2). It already
// names the team, where it stands, and links to its owner's profile, so team links lead somewhere.
function TeamPage({ leagueId, token, onUnauthorized }) {
  const { teamId: rawTeamId } = useParams();
  const teamId = parseId(rawTeamId);
  const { summary, standings, error, isLoading, refresh } = useLeague(leagueId, token, onUnauthorized);

  if (isLoading && !summary) {
    return <PageSkeleton label="Loading the team…" />;
  }
  if (error && !summary) {
    return <ErrorState title="Could not load the team" message={error} onRetry={refresh} />;
  }
  const team = summary?.teams.find((t) => t.id === teamId) ?? null;
  if (!team) {
    return (
      <EmptyState
        as="h1"
        title="Team not found"
        action={
          <Link className="button" to={paths.standings(leagueId)}>
            Back to the standings
          </Link>
        }
      >
        This league has no team at this address.
      </EmptyState>
    );
  }

  const row = standings.find((r) => r.teamId === team.id);
  const isMine = summary.myTeam?.id === team.id;
  return (
    <ComingSoon
      eyebrow={summary.name}
      title={team.name}
      backTo={paths.standings(leagueId)}
      backLabel="Back to the standings"
      actions={
        team.ownerId != null && (
          <Link className="button" to={paths.user(team.ownerId)}>
            View the owner’s profile
          </Link>
        )
      }
    >
      <p>
        {isMine && 'Your team. '}
        {row ? `Ranked #${row.rank} of ${standings.length} with ${fmtPts(row.total)} points.` : 'Not ranked yet.'}
        {team.bot && ' A bot fills this seat.'}
      </p>
      <p className="muted small">Full team pages, with the roster and every month’s calls, are on the way.</p>
    </ComingSoon>
  );
}

export default TeamPage;
