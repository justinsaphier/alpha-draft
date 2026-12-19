import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';
import { pointsTone } from '../../utils/calls.js';
import { fmtPts } from '../../utils/points.js';
import RankMove from './RankMove.jsx';

const TOP = 5;

// The top five, and you if you are further down.
function StandingsSnapshot({ leagueId, standings, myTeamId, finished }) {
  const mine = standings.find((row) => row.teamId === myTeamId);
  const rows = standings.slice(0, TOP);
  if (mine && !rows.includes(mine)) rows.push(mine);
  return (
    <section className="panel" aria-labelledby="home-standings-title">
      <div className="panel__head">
        <h2 id="home-standings-title">{finished ? 'Final standings' : 'Standings'}</h2>
        <Link className="text-link small" to={paths.standings(leagueId)}>
          Full table
        </Link>
      </div>
      <ol className="home-table">
        {rows.map((row, index) => (
          <li
            key={row.teamId}
            value={row.rank}
            className={`${row.teamId === myTeamId ? 'is-mine' : ''}${index === TOP && row.rank > TOP + 1 ? ' is-apart' : ''}`}
          >
            <span className={`rank ${row.rank <= 3 ? `rank--${row.rank}` : ''}`}>{row.rank}</span>
            <RankMove rank={row.rank} previousRank={row.previousRank} />
            <Link className="home-score__name" to={paths.team(leagueId, row.teamId)}>
              <span className="dot" style={{ background: row.color }} aria-hidden="true" />
              {row.name}
            </Link>
            <span className={`num ${pointsTone(row.total)}`}>{fmtPts(row.total)}</span>
          </li>
        ))}
      </ol>
      <Link className="text-link small" to={paths.powerRankings(leagueId)}>
        Power rankings
      </Link>
    </section>
  );
}

export default StandingsSnapshot;
