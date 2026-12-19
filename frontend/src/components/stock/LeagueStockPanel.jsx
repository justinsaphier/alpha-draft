import { useEffect, useState } from 'react';
import { livePoints, useLiveQuote } from '../../live/index.js';
import { getLeagueStock } from '../../services/stockResearchService.js';
import { fmtPts } from '../../utils/points.js';
import { formatReturn, toneOf } from '../../utils/stockMath.js';
import ErrorState from '../ui/ErrorState.jsx';
import { SkeletonText } from '../ui/Skeleton.jsx';
import OwnerChip from './OwnerChip.jsx';

// The stock in this league: where it was drafted, and each month's return with the call its owner
// made. Only months that have locked are there; the server never sends next month's calls.
function LeagueStockPanel({ leagueId, ticker, token }) {
  const key = `${leagueId}|${ticker}`;
  const [loaded, setLoaded] = useState({ key: null, data: null, error: null });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let current = true;
    getLeagueStock(leagueId, ticker, token).then(
      (data) => current && setLoaded({ key: `${leagueId}|${ticker}`, data, error: null }),
      (error) => current && setLoaded({ key: `${leagueId}|${ticker}`, data: null, error }),
    );
    return () => {
      current = false;
    };
  }, [leagueId, ticker, token, attempt]);

  const { data, error } = loaded.key === key ? loaded : { data: null, error: null };
  return (
    <section className="panel" aria-labelledby="league-stock-title">
      <h2 id="league-stock-title">In this league</h2>
      {error &&
        (error.status === 403 ? (
          <p className="muted">{error.message}</p>
        ) : (
          <ErrorState title="Could not load the league details" message={error.message} onRetry={() => setAttempt((n) => n + 1)} />
        ))}
      {!data && !error && (
        <div role="status">
          <span className="sr-only">Loading the league details…</span>
          <SkeletonText lines={4} />
        </div>
      )}
      {data && <Details data={data} leagueId={leagueId} />}
    </section>
  );
}

function Details({ data, leagueId }) {
  const { ownership, months, leagueStatus } = data;
  return (
    <>
      <p>{draftLine(ownership, leagueStatus)}</p>
      {months.length > 0 ? (
        <table className="month-table">
          <caption className="sr-only">Monthly returns and calls on {data.ticker}</caption>
          <thead>
            <tr>
              <th scope="col">Month</th>
              <th scope="col" className="num">
                Return
              </th>
              <th scope="col">Call</th>
              <th scope="col" className="num">
                Points
              </th>
            </tr>
          </thead>
          <tbody>
            {[...months].reverse().map((month) =>
              month.state === 'LIVE' ? (
                <LiveMonthRow key={month.month} month={month} ticker={data.ticker} leagueId={leagueId} />
              ) : (
                <MonthRow key={month.month} month={month} leagueId={leagueId} returnPct={month.returnPct} points={month.call?.points} />
              ),
            )}
          </tbody>
        </table>
      ) : (
        <p className="muted small">Monthly returns and calls show here once the season starts.</p>
      )}
    </>
  );
}

function draftLine({ available, drafted, spot }, leagueStatus) {
  if (drafted) {
    return `Drafted by ${drafted.teamName} in round ${drafted.round}, pick ${drafted.pick} overall.`;
  }
  if (leagueStatus === 'REGISTRATION') {
    return `The draft has not started. This stock would fill a ${spot} spot.`;
  }
  return available ? `Nobody has it. It fills a ${spot} spot.` : `Picked up after the draft. It fills a ${spot} spot.`;
}

// The live month, at the live price, with the same sums as every other live score on the site.
function LiveMonthRow({ month, ticker, leagueId }) {
  const quote = useLiveQuote(ticker);
  const call = month.call ?? { direction: 'LONG', levered: false };
  const row = { ticker, direction: call.direction, levered: call.levered, startPrice: month.startPrice, livePrice: month.endPrice };
  const [live] = livePoints([row], quote ? { [ticker]: quote } : {}).rows;
  const known = month.startPrice != null && live.livePrice != null;
  return (
    <MonthRow month={month} leagueId={leagueId} returnPct={known ? live.returnPct : null} points={known && month.call ? live.points : null} />
  );
}

function MonthRow({ month, leagueId, returnPct, points }) {
  const { call } = month;
  return (
    <tr>
      <th scope="row">
        {month.label}
        {month.state === 'LIVE' && <span className="month-table__live">Live</span>}
      </th>
      <td className={`num ${toneOf(returnPct)}`}>{formatReturn(returnPct, 2)}</td>
      <td>
        {call ? (
          <span className="month-table__call">
            <span className={`pill pill--${call.direction.toLowerCase()}`}>
              {call.direction === 'SHORT' ? 'Short' : 'Long'}
              {call.levered && ' 2x'}
            </span>
            <OwnerChip leagueId={leagueId} owner={{ teamId: call.teamId, name: call.teamName, color: call.teamColor }} />
          </span>
        ) : (
          <span className="muted">No call</span>
        )}
      </td>
      <td className={`num ${toneOf(points)}`}>{fmtPts(points)}</td>
    </tr>
  );
}

export default LeagueStockPanel;
