import { Link } from 'react-router';
import { fmtPts } from '../utils/points.js';
import DivergingBar from './charts/DivergingBar.jsx';

// The league table: rank, team, one column per finished month, the live month and the season total.
// Clicking a row selects that team (when onSelect is given). With teamHref (teamId -> URL), each
// team name is also a link to the team's page.
function StandingsTable({ standings, monthLabels, selectedId, onSelect, teamHref }) {
  if (standings.length === 0) {
    return <p className="empty">No teams yet.</p>;
  }
  return (
    <div className="table-wrap">
      <table className="standings">
        <thead>
          <tr>
            <th>#</th>
            <th>Team</th>
            {monthLabels.map((label) => (
              <th key={label} className="num">
                {label}
              </th>
            ))}
            <th className="num">Live</th>
            <th className="num">Total</th>
            <th className="bar-col"><span className="sr-only">Total, as a bar</span></th>
            <th className="num">Best</th>
          </tr>
        </thead>
        <tbody>
          {standings.map((row) => (
            <tr
              key={row.teamId}
              className={[onSelect ? 'is-clickable' : '', row.teamId === selectedId ? 'is-selected' : ''].join(' ')}
              onClick={onSelect ? () => onSelect(row.teamId) : undefined}
            >
              <td>
                <span className={`rank ${row.rank <= 3 ? `rank--${row.rank}` : ''}`}>{row.rank}</span>
              </td>
              <td>
                <span className="dot" style={{ background: row.color }} aria-hidden="true" />
                {teamHref ? (
                  // The link opens the team's page; it should not also select the row.
                  <Link className="text-link" to={teamHref(row.teamId)} onClick={(event) => event.stopPropagation()}>
                    {row.name}
                  </Link>
                ) : (
                  row.name
                )}
                {row.bot && <span className="badge">bot</span>}
              </td>
              {/* monthly only holds finished months, so pad to one cell per month header. */}
              {monthLabels.map((_, i) => row.monthly?.[i] ?? null).map((points, i) => (
                <td key={i} className={`num ${points == null ? 'muted' : points >= 0 ? 'pos' : 'neg'}`}>
                  {fmtPts(points)}
                </td>
              ))}
              <td className={`num ${row.live == null ? '' : row.live >= 0 ? 'pos' : 'neg'}`}>{row.live == null ? '—' : fmtPts(row.live)}</td>
              <td className={`num strong ${row.total >= 0 ? 'pos' : 'neg'}`}>{fmtPts(row.total)}</td>
              <td className="bar-col">
                <DivergingBar value={row.total} values={standings.map((r) => r.total)} />
              </td>
              <td className="num">{fmtPts(row.best)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export default StandingsTable;
