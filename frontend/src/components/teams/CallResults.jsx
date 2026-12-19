import { Link } from 'react-router';
import { LivePrice } from '../../live/index.js';
import { paths } from '../../routes/paths.js';
import { pointsTone } from '../../utils/calls.js';
import { formatPrice } from '../../utils/format.js';
import { fmtPts } from '../../utils/points.js';
import { returnTone } from '../../utils/trades.js';
import DivergingBar from '../charts/DivergingBar.jsx';
import CallPill from './CallPill.jsx';

const percent = (value) => (value == null ? '—' : `${value >= 0 ? '+' : ''}${value.toFixed(2)}%`);

// How each call of a started month did. rows and total come from useTeamSheet() or scoreSheet(), so
// a live month ticks.
function CallResults({ leagueId, sheet, rows, total }) {
  const points = rows.map((row) => row.points ?? 0);
  return (
    <div className="table-wrap">
      <table className="call-results">
        <caption className="sr-only">{sheet.label} calls and points</caption>
        <thead>
          <tr>
            <th>Stock</th>
            <th>Call</th>
            <th className="num call-results__price">Start</th>
            <th className="num call-results__price">{sheet.finished ? 'End' : 'Now'}</th>
            <th className="num">Return</th>
            <th className="num">Points</th>
            <th className="bar-col call-results__bar">
              <span className="sr-only">Share of the points</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr key={row.ticker}>
              <td>
                <Link className="ticker-link mono strong" to={paths.stock(leagueId, row.ticker)}>
                  {row.ticker}
                </Link>
                <span className="call-results__name">{row.name}</span>
              </td>
              <td>
                <CallPill direction={row.direction} levered={row.levered} />
              </td>
              <td className="num call-results__price">{formatPrice(row.startPrice) || '—'}</td>
              <td className="num call-results__price">
                {sheet.finished ? formatPrice(row.endPrice) || '—' : <LivePrice ticker={row.ticker} placeholder={formatPrice(row.price) || '—'} />}
              </td>
              <td className={`num ${returnTone(row.returnPct)}`}>{percent(row.returnPct)}</td>
              <td className={`num ${pointsTone(row.points)}`}>{fmtPts(row.points)}</td>
              <td className="bar-col call-results__bar">
                <DivergingBar value={row.points ?? 0} values={points} />
              </td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr>
            <th scope="row" colSpan={2}>
              {sheet.finished ? 'Total' : 'Total so far'}
            </th>
            <td className="call-results__price" colSpan={2} />
            <td />
            <td className={`num ${pointsTone(total)}`}>{fmtPts(total)}</td>
            <td className="call-results__bar" />
          </tr>
        </tfoot>
      </table>
    </div>
  );
}

export default CallResults;
