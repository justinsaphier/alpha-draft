import { Link } from 'react-router';
import { LivePrice } from '../../live/index.js';
import { paths } from '../../routes/paths.js';
import { formatPrice } from '../../utils/format.js';

// "Drafted #13, round 2", "By trade, Feb 2027" or "Picked up, Feb 2027".
function arrival(row) {
  if (row.source === 'TRADE') return `By trade, ${row.sinceLabel}`;
  if (row.source === 'PICKUP') return `Picked up, ${row.sinceLabel}`;
  return row.draftOverall == null ? '—' : `Drafted #${row.draftOverall}, round ${row.draftRound}`;
}

// A team's six stocks in spot order, with live prices and how each one got there.
function RosterTable({ leagueId, label, roster }) {
  return (
    <div className="table-wrap">
      <table className="team-roster">
        <caption className="sr-only">{label} roster</caption>
        <thead>
          <tr>
            <th>Stock</th>
            <th className="num">Price</th>
            <th className="team-roster__spot">Sector</th>
            <th>How</th>
          </tr>
        </thead>
        <tbody>
          {roster.map((row) => (
            <tr key={row.spot}>
              <td>
                <Link className="ticker-link mono strong" to={paths.stock(leagueId, row.ticker)}>
                  {row.ticker}
                </Link>
                <span className="call-results__name">{row.name}</span>
              </td>
              <td className="num">
                <LivePrice ticker={row.ticker} showPercent placeholder={formatPrice(row.price) || '—'} />
              </td>
              <td className="team-roster__spot">{row.sector}</td>
              <td className="team-roster__how">{arrival(row)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export default RosterTable;
