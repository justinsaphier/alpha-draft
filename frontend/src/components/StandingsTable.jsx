import { Link } from 'react-router';
import { pointsTone } from '../utils/calls.js';
import { fmtPts } from '../utils/points.js';
import DivergingBar from './charts/DivergingBar.jsx';
import RankMove from './home/RankMove.jsx';

// Four strengths of green or red: the best or worst month in the table is the strongest.
function tint(points, biggest) {
  if (points == null || biggest === 0 || Math.abs(points) < 0.05) return '';
  const step = Math.min(4, Math.ceil((Math.abs(points) / biggest) * 4));
  return `tint-${points > 0 ? 'up' : 'down'}-${step}`;
}

// The league table: rank (with the places moved last month), team, season total, the live month and one
// column per month of the season. liveById has each team's points this month at live prices, { [teamId]:
// points }. teamHref(teamId, month) is the team's page, at one month when given; compareHref(teamId)
// compares that team with yours.
function StandingsTable({ standings, monthLabels, liveById, liveMonth = null, myTeamId, teamHref, compareHref }) {
  if (standings.length === 0) {
    return <p className="empty">No teams yet.</p>;
  }
  const biggest = Math.max(0, ...standings.flatMap((row) => row.monthly.map(Math.abs)));
  const totals = standings.map((row) => row.total);
  return (
    <div className="table-wrap">
      <table className="standings">
        <caption className="sr-only">Season standings with points by month</caption>
        <thead>
          <tr>
            <th scope="col">#</th>
            <th scope="col" className="standings__team">
              Team
            </th>
            <th scope="col" className="num">
              Total
            </th>
            <th scope="col" className="bar-col standings__bar">
              <span className="sr-only">Total, as a bar</span>
            </th>
            {monthLabels.map((label, month) => (
              <th key={label} scope="col" className="num">
                {label}
                {month === liveMonth && <span className="standings__live">Live</span>}
              </th>
            ))}
            {compareHref && (
              <th scope="col">
                <span className="sr-only">Compare</span>
              </th>
            )}
          </tr>
        </thead>
        <tbody>
          {standings.map((row) => (
            <tr key={row.teamId} className={row.teamId === myTeamId ? 'is-mine' : ''}>
              <td className="standings__rank">
                <span className={`rank ${row.rank <= 3 ? `rank--${row.rank}` : ''}`}>{row.rank}</span>
                <RankMove rank={row.rank} previousRank={row.previousRank} />
              </td>
              <th scope="row" className="standings__team">
                <Link className="home-score__name" to={teamHref(row.teamId)}>
                  <span className="dot" style={{ background: row.color }} aria-hidden="true" />
                  {row.name}
                </Link>
                {row.teamId === myTeamId && <span className="badge">You</span>}
                {row.bot && <span className="badge">bot</span>}
              </th>
              <td className={`num strong ${pointsTone(row.total)}`}>{fmtPts(row.total)}</td>
              <td className="bar-col standings__bar">
                <DivergingBar value={row.total} values={totals} />
              </td>
              {/* monthly only holds finished months, so the rest of the season gets a dash. */}
              {monthLabels.map((label, month) => {
                if (month === liveMonth) {
                  const live = liveById?.[row.teamId] ?? row.live;
                  return (
                    <td key={label} className="num standings__cell">
                      <Link className={pointsTone(live)} to={teamHref(row.teamId, month)}>
                        {fmtPts(live)}
                      </Link>
                    </td>
                  );
                }
                const points = row.monthly[month];
                return (
                  <td key={label} className={`num standings__cell ${tint(points, biggest)}`}>
                    {points == null ? (
                      <span className="muted">—</span>
                    ) : (
                      <Link to={teamHref(row.teamId, month)}>
                        {fmtPts(points)}
                        {month === row.bestMonth && (
                          <>
                            <span className="standings__best" aria-hidden="true">
                              ★
                            </span>
                            {' '}
                            <span className="sr-only">best month</span>
                          </>
                        )}
                      </Link>
                    )}
                  </td>
                );
              })}
              {compareHref && (
                <td>
                  {row.teamId !== myTeamId && (
                    <Link className="text-link small standings__compare" to={compareHref(row.teamId)}>
                      Compare{' '}<span className="sr-only">{row.name} with your team</span>
                    </Link>
                  )}
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export default StandingsTable;
