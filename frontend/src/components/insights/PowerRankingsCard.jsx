import { Link } from 'react-router';
import useLoaded from '../../hooks/useLoaded.js';
import { paths } from '../../routes/paths.js';
import { getPowerRankings } from '../../services/insightsService.js';
import { allPlayText } from '../../utils/recap.js';
import { Move, TeamTag } from './pieces.jsx';
import '../../styles/insights.css';

const TOP = 3;

// The top three of the power rankings, plus the player's own team, for the standings page. It loads
// its own data and shows nothing until a month is scored.
function PowerRankingsCard({ leagueId, token }) {
  const { data } = useLoaded(`${leagueId}`, () => getPowerRankings(leagueId, null, token));
  if (!data || data.month == null) return null;
  const rows = data.rows.filter((row) => row.rank <= TOP || row.team.id === data.myTeamId);
  return (
    <section className="panel">
      <div className="panel__head">
        <div>
          <h2>Power rankings</h2>
          <p className="muted small">Form and consistency as well as points, after {data.label}.</p>
        </div>
        <Link className="button" to={paths.powerRankings(leagueId)}>
          See all
        </Link>
      </div>
      <ol className="power-mini">
        {rows.map((row) => (
          <li key={row.team.id}>
            <span className={`rank rank--${row.rank}`}>{row.rank}</span>
            <TeamTag leagueId={leagueId} team={row.team} mine={row.team.id === data.myTeamId} owner={false} />
            <span className="mono muted small">
              <span className="sr-only">All-play record </span>
              {allPlayText(row.allPlay)}
            </span>
            <Move places={row.move} />
          </li>
        ))}
      </ol>
    </section>
  );
}

export default PowerRankingsCard;
