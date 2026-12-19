import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';

// The league's teams between the draft's start and the season's: a list to click through and, once the
// draft is done, who has sent their first calls (not what they are: those stay secret until they lock).
function TeamsPanel({ summary, board }) {
  const calls = new Map((board?.teams ?? []).map((team) => [team.teamId, team.calls]));
  return (
    <section className="panel" aria-labelledby="home-teams-title">
      <h2 id="home-teams-title">Teams</h2>
      <ul className="home-seats">
        {summary.teams.map((team) => (
          <li key={team.id}>
            <Link className="home-score__name" to={paths.team(summary.id, team.id)}>
              <span className="dot" style={{ background: team.color }} aria-hidden="true" />
              {team.name}
            </Link>
            {team.id === summary.myTeam?.id && <span className="badge">You</span>}
            {team.bot && <span className="badge">Bot</span>}
            {calls.get(team.id) === 'SUBMITTED' && <span className="home-seats__owner pos small">Calls in</span>}
            {calls.get(team.id) === 'OPEN' && <span className="home-seats__owner muted small">No calls yet</span>}
          </li>
        ))}
      </ul>
    </section>
  );
}

export default TeamsPanel;
