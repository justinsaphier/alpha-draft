import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { useToast } from '../components/toast/useToast.js';
import useLeague from '../hooks/useLeague.js';
import { paths } from '../routes/paths.js';
import { getCalls, saveCalls } from '../services/leagueService.js';
import { formatPrice } from '../utils/format.js';

// The month whose calls you set now: the first month before the season, otherwise the month after the live one.
function defaultMonth(summary) {
  switch (summary.status) {
    case 'PRESEASON':
      return 0;
    case 'IN_SEASON':
      return Math.min(summary.currentMonth + 1, summary.monthLabels.length - 1);
    case 'COMPLETE':
      return summary.monthLabels.length - 1;
    default:
      return 0;
  }
}

// Long or short on each roster stock, plus one 2x pick. Calls for a month are set during the month
// before it and lock when it starts; a month you do not submit carries over last month's calls.
function CallsPage({ leagueId, token, onUnauthorized }) {
  const { summary, refresh, isLoading } = useLeague(leagueId, token, onUnauthorized);
  const toast = useToast();
  // The month tab picked; until one is picked, the month whose calls are open now.
  const [chosenMonth, setMonth] = useState(null);
  const month = chosenMonth ?? (summary ? defaultMonth(summary) : null);
  const [sheet, setSheet] = useState(null);
  const [directions, setDirections] = useState({});
  const [levered, setLevered] = useState(null);
  const [error, setError] = useState(null);
  const [isBusy, setIsBusy] = useState(false);
  const nextChange = sheet?.label;

  useEffect(() => {
    if (month === null || !summary?.myTeam) {
      return undefined;
    }
    let cancelled = false;
    getCalls(leagueId, month, token)
      .then((next) => {
        if (cancelled) return;
        setSheet(next);
        // Every roster stock starts as Long, the same default the screen shows, unless the server has a call for it.
        const saved = Object.fromEntries(next.picks.map((p) => [p.ticker, p.direction]));
        setDirections(Object.fromEntries(summary.myTeam.roster.map((r) => [r.ticker, saved[r.ticker] ?? 'LONG'])));
        setLevered(next.levered);
        setError(null);
      })
      .catch((err) => {
        if (!cancelled) setError(err.message);
      });
    return () => {
      cancelled = true;
    };
  }, [month, token, summary?.myTeam]); // eslint-disable-line react-hooks/exhaustive-deps

  if (isLoading && !summary) {
    return <p className="loading">Loading your calls…</p>;
  }
  if (!summary?.myTeam) {
    return <p className="empty">Calls are for league members. {summary?.myRequest ? 'Your join request is pending.' : 'Join the league first.'}</p>;
  }

  const roster = summary.myTeam.roster;
  const editable = Boolean(sheet?.editable);
  const priceOf = (ticker) => roster.find((r) => r.ticker === ticker)?.price;
  // A locked month shows its start close and its end close (today's close while the month is live).
  const locked = Boolean(sheet?.locked);
  const pickOf = (ticker) => sheet?.picks?.find((p) => p.ticker === ticker);
  const endOf = (ticker) => pickOf(ticker)?.endPrice ?? priceOf(ticker);
  const finished = locked && Boolean(sheet?.picks?.some((p) => p.endPrice != null));
  const returnOf = (ticker) => {
    const start = Number(pickOf(ticker)?.startPrice);
    const end = Number(endOf(ticker));
    return start > 0 && end > 0 ? ((end - start) / start) * 100 : null;
  };

  async function run(action, success) {
    setIsBusy(true);
    setError(null);
    try {
      const next = await action();
      setSheet(next);
      toast.success(success);
      await refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setIsBusy(false);
    }
  }

  return (
    <div className="calls">
      <div className="tabs" role="tablist" aria-label="Month">
        {summary.monthLabels.map((label, index) => (
          <button
            key={label}
            type="button"
            role="tab"
            aria-selected={month === index}
            className={`tab ${month === index ? 'is-active' : ''}`}
            onClick={() => setMonth(index)}
          >
            {label}
          </button>
        ))}
      </div>

      <section className="panel">
        <div className="panel__head">
          <h2>{summary.monthLabels[month] ?? ''} calls</h2>
          {sheet && (
            <span className={`pill ${editable ? 'pill--open' : 'pill--locked'}`}>
              {editable ? `Open until ${nextChange} starts` : 'Locked'}
            </span>
          )}
        </div>
        {!editable && sheet && (
          <p className="muted">
            {sheet.locked ? 'This month has started, so these calls are final.' : 'Calls for this month are not open yet.'}
          </p>
        )}
        {editable && (
          <p className="muted small">
            Change your calls as often as you like. They lock when {nextChange} starts.
          </p>
        )}

        <div className="table-wrap">
          <table className="calls-table">
            <thead>
              <tr>
                <th>Ticker</th>
                <th>Company</th>
                {locked ? (
                  <>
                    <th className="num">Start</th>
                    <th className="num">{finished ? 'End' : 'Now'}</th>
                    <th className="num">Return</th>
                  </>
                ) : (
                  <th className="num">Close</th>
                )}
                <th>Call</th>
                <th className="center">2x</th>
              </tr>
            </thead>
            <tbody>
              {roster.map((row) => {
                const dir = directions[row.ticker] ?? 'LONG';
                return (
                  <tr key={row.ticker}>
                    <td className="mono strong">
                      <Link className="ticker-link" to={paths.stock(leagueId, row.ticker)}>
                        {row.ticker}
                      </Link>
                    </td>
                    <td>{row.name}</td>
                    {locked ? (
                      <>
                        <td className="num">{formatPrice(pickOf(row.ticker)?.startPrice) || '—'}</td>
                        <td className="num">{formatPrice(endOf(row.ticker)) || '—'}</td>
                        <td className={`num ${(returnOf(row.ticker) ?? 0) >= 0 ? 'pos' : 'neg'}`}>
                          {returnOf(row.ticker) == null
                            ? '—'
                            : `${returnOf(row.ticker) >= 0 ? '+' : ''}${returnOf(row.ticker).toFixed(2)}%`}
                        </td>
                      </>
                    ) : (
                      <td className="num">{formatPrice(priceOf(row.ticker)) || '—'}</td>
                    )}
                    <td>
                      {editable ? (
                        <div className="segmented" role="group" aria-label={`Call for ${row.ticker}`}>
                          {['LONG', 'SHORT'].map((option) => (
                            <button
                              key={option}
                              type="button"
                              aria-pressed={dir === option}
                              className={dir === option ? 'is-on' : ''}
                              onClick={() => setDirections((cur) => ({ ...cur, [row.ticker]: option }))}
                            >
                              {option === 'LONG' ? 'Long' : 'Short'}
                            </button>
                          ))}
                        </div>
                      ) : (
                        <span className={`pill ${dir === 'LONG' ? 'pill--long' : 'pill--short'}`}>
                          {dir === 'LONG' ? 'Long' : 'Short'}
                        </span>
                      )}
                    </td>
                    <td className="center">
                      <input
                        type="radio"
                        name="levered"
                        aria-label={`2x on ${row.ticker}`}
                        disabled={!editable}
                        checked={levered === row.ticker}
                        onChange={() => setLevered(row.ticker)}
                      />
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>

        {editable && (
          <div className="actions">
            <button
              type="button"
              className="button button--primary"
              disabled={isBusy || !levered}
              onClick={() => run(() => saveCalls(leagueId, month, directions, levered, token), `Saved. You can change these until ${nextChange} starts.`)}
            >
              Save calls
            </button>
            {!levered && <span className="muted small">Pick one 2x call to save.</span>}
          </div>
        )}
        {error && <p className="notice notice--error" role="alert">{error}</p>}
      </section>
    </div>
  );
}

export default CallsPage;
