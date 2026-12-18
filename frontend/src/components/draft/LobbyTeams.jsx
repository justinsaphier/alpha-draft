import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';
import InviteLink from '../leagues/InviteLink.jsx';

// Who plays, and who has the draft room open right now.
function LobbyTeams({ summary, teamsInRoom, myTeamId, leagueId }) {
  const here = new Set(teamsInRoom);
  const open = Math.max(0, summary.leagueSize - summary.teams.length);
  return (
    <>
      <div className="panel__head">
        <h2>Teams</h2>
        <span className="muted small">
          {summary.teams.length} of {summary.leagueSize}
        </span>
      </div>
      <ul className="dr-teams">
        {summary.teams.map((team) => (
          <li key={team.id}>
            <span className="dr-swatch" style={{ '--team': team.color }} aria-hidden="true" />
            <span className="dr-teams__name">
              <Link className="text-link" to={paths.team(leagueId, team.id)}>
                {team.name}
              </Link>
              {team.id === myTeamId && <span className="badge">you</span>}
            </span>
            <span className={here.has(team.id) ? 'dr-here' : 'muted small'}>{here.has(team.id) ? 'In the room' : 'Away'}</span>
          </li>
        ))}
      </ul>
      {open > 0 && (
        <p className="muted small">
          {open === 1 ? 'One seat is open.' : `${open} seats are open.`} Bots fill empty seats when the draft starts.
        </p>
      )}
      {open > 0 && summary.inviteCode && <InviteLink code={summary.inviteCode} leagueName={summary.name} />}
    </>
  );
}

export default LobbyTeams;
