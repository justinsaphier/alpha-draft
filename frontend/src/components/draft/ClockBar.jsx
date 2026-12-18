import { clockText, nextPickText } from './draftMath.js';
import useSecondsUntil from './useSecondsUntil.js';

// Always on screen during the draft: who is picking, how long they have, and when you are next.
function ClockBar({ draft, offset, children }) {
  const turn = draft.picks.find((p) => p.overall === draft.currentOverall) ?? null;
  const next = nextPickText(draft);
  return (
    <div className={`dr-clock${draft.myTurn ? ' is-mine' : ''}`} style={{ '--team': turn?.teamColor }}>
      <div className="dr-clock__row">
        <div className="dr-clock__who">
          <h1 className="dr-clock__name">
            {draft.myTurn ? (
              'It’s your pick!'
            ) : (
              <>
                <span className="sr-only">On the clock: </span>
                <span className="dr-swatch" aria-hidden="true" />
                {draft.onTheClock}
              </>
            )}
          </h1>
          {turn && (
            <p className="dr-clock__meta">
              Round {turn.round} · Pick {turn.overall} of {draft.picks.length} · {turn.spotLabel}
            </p>
          )}
          {next && !draft.myTurn && <p className="dr-clock__next">{next}</p>}
        </div>
        {draft.onTheClockUntil && (
          <Countdown until={draft.onTheClockUntil} offset={offset} total={draft.pickSeconds} isMine={draft.myTurn} />
        )}
      </div>
      {children}
    </div>
  );
}

function Countdown({ until, offset, total, isMine }) {
  const left = useSecondsUntil(until, offset);
  const tone = left <= 10 ? ' is-urgent' : left <= 30 ? ' is-low' : '';
  const picking = isMine ? 'picking for you…' : 'picking for them…';
  return (
    <div className={`dr-timer${tone}`} role="timer" aria-label="Time left on this pick">
      <span className="dr-timer__value">{clockText(left)}</span>
      <span className="dr-timer__label">{left === 0 ? picking : isMine ? 'to pick' : 'on the clock'}</span>
      <span className="dr-timer__track" aria-hidden="true">
        <span style={{ width: `${Math.min(100, (left / Math.max(1, total)) * 100)}%` }} />
      </span>
    </div>
  );
}

export default ClockBar;
