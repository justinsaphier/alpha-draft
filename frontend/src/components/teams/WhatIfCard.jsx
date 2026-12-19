import { useEffect, useId, useState } from 'react';
import { getWhatIf } from '../../services/teamService.js';
import { perfectCalls, pointsTone, scoreCalls } from '../../utils/calls.js';
import { fmtPts } from '../../utils/points.js';
import DivergingBar from '../charts/DivergingBar.jsx';
import ErrorState from '../ui/ErrorState.jsx';
import { SkeletonText } from '../ui/Skeleton.jsx';
import CallControls from './CallControls.jsx';
import '../../styles/teams.css';

// The report card of a finished month: what the calls scored, what perfect ones would have, the one
// change worth the most, and a simulator to try other calls. Key it by team and month.
function WhatIfCard({ leagueId, teamId, month, token, mine }) {
  const [loaded, setLoaded] = useState({ card: null, error: null });
  const [attempt, setAttempt] = useState(0);
  const [isOpen, setIsOpen] = useState(false);

  useEffect(() => {
    let cancelled = false;
    getWhatIf(leagueId, teamId, month, token).then(
      (card) => {
        if (!cancelled) setLoaded({ card, error: null });
      },
      (err) => {
        if (!cancelled) setLoaded((old) => (old.card ? old : { card: null, error: err.message }));
      },
    );
    return () => {
      cancelled = true;
    };
  }, [leagueId, teamId, month, token, attempt]);

  const { card, error } = loaded;
  if (error) {
    return <ErrorState title="Could not load the report card" message={error} onRetry={() => setAttempt((n) => n + 1)} />;
  }
  if (!card) {
    return (
      <section className="panel" role="status">
        <h2>What if?</h2>
        <span className="sr-only">Loading the report card…</span>
        <SkeletonText lines={4} />
      </section>
    );
  }
  // Nothing could be scored, so there is nothing to compare.
  if (card.picks.every((pick) => pick.returnPct == null)) return null;

  const bars = [
    { label: 'Scored', value: card.actual },
    { label: 'Everything long', value: card.allLong },
    { label: 'Perfect calls', value: card.perfect },
  ];
  const values = bars.map((bar) => bar.value);
  return (
    <section className="panel what-if">
      <div className="panel__head">
        <h2>What if? · {card.label}</h2>
        {card.provisional && <span className="pill pill--open">So far</span>}
      </div>
      <p className="what-if__lead">
        {card.bestFix ? (
          <>
            Perfect calls would have scored <strong>{fmtPts(card.perfect)}</strong>. The best single change was{' '}
            <strong>{card.bestFix.text}</strong>, worth <strong className="pos">{fmtPts(card.bestFix.gain)}</strong>.
          </>
        ) : (
          <>Nothing to fix. {mine ? 'You' : 'This team'} made perfect calls.</>
        )}
      </p>
      <dl className="what-if__bars">
        {bars.map((bar) => (
          <div key={bar.label}>
            <dt>{bar.label}</dt>
            <dd className={`mono ${pointsTone(bar.value)}`}>{fmtPts(bar.value)}</dd>
            <dd className="what-if__bar">
              <DivergingBar value={bar.value} values={values} />
            </dd>
          </div>
        ))}
      </dl>
      <p className="muted small">
        {mine ? 'Your' : 'The'} long and short calls {card.callSkill >= 0 ? 'added' : 'cost'}{' '}
        {Math.abs(card.callSkill).toFixed(1)} points compared with going long on everything.
      </p>
      <div>
        <button type="button" className="button" aria-expanded={isOpen} onClick={() => setIsOpen((open) => !open)}>
          {isOpen ? 'Close the simulator' : 'Try other calls'}
        </button>
      </div>
      {isOpen && <Simulator card={card} />}
    </section>
  );
}

// Changes are scored here in the browser with the same formula as the standings; nothing is saved.
function Simulator({ card }) {
  const group = useId();
  const actual = {
    directions: Object.fromEntries(card.picks.map((pick) => [pick.ticker, pick.direction ?? 'LONG'])),
    levered: card.picks.find((pick) => pick.levered)?.ticker ?? null,
  };
  const [calls, setCalls] = useState(actual);
  const { rows, total } = scoreCalls(card.picks, calls.directions, calls.levered);
  const pointsOf = Object.fromEntries(rows.map((row) => [row.ticker, row.points]));
  const gap = total - card.actual;
  const changed =
    calls.levered !== actual.levered || card.picks.some((pick) => calls.directions[pick.ticker] !== actual.directions[pick.ticker]);

  return (
    <div className="simulator">
      <ul className="simulator__rows">
        {card.picks.map((pick) => (
          <li key={pick.ticker} className="simulator__row">
            <span className="simulator__stock">
              <span className="mono strong">{pick.ticker}</span>
              <span className="muted small mono">
                {pick.returnPct == null ? 'no price' : `${pick.returnPct >= 0 ? '+' : ''}${pick.returnPct.toFixed(1)}%`}
              </span>
            </span>
            <CallControls
              ticker={pick.ticker}
              name={`what-if-${group}`}
              direction={calls.directions[pick.ticker]}
              levered={calls.levered === pick.ticker}
              onDirection={(ticker, direction) =>
                setCalls((old) => ({ ...old, directions: { ...old.directions, [ticker]: direction } }))
              }
              onLever={(levered) => setCalls((old) => ({ ...old, levered }))}
            />
            <span className={`simulator__points mono ${pointsTone(pointsOf[pick.ticker])}`}>{fmtPts(pointsOf[pick.ticker])}</span>
          </li>
        ))}
      </ul>
      <p className="simulator__total" aria-live="polite">
        These calls: <strong className={`mono ${pointsTone(total)}`}>{fmtPts(total)}</strong>
        {changed && (
          <span className="muted">
            {' '}
            ({fmtPts(gap)} against the real {fmtPts(card.actual)})
          </span>
        )}
      </p>
      <div className="actions">
        <button type="button" className="button button--small" onClick={() => setCalls(perfectCalls(card.picks))}>
          Show perfect calls
        </button>
        <button type="button" className="button button--small button--quiet" disabled={!changed} onClick={() => setCalls(actual)}>
          Back to the real calls
        </button>
      </div>
    </div>
  );
}

export default WhatIfCard;
