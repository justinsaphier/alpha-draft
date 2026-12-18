import { useEffect, useRef, useState } from 'react';
import { LivePrice } from '../../live/index.js';
import { formatPrice } from '../../utils/format.js';
import ErrorState from '../ui/ErrorState.jsx';
import { SkeletonText } from '../ui/Skeleton.jsx';
import { moved } from './draftMath.js';
import StockLink from './StockLink.jsx';

// How many queue rows follow a live price (see the budget in AvailableStocks). The rest show the close.
const LIVE_ROWS = 10;

// Your queue, best first, with the stock that would be picked for you marked. Reorder with the arrow
// buttons, or with Alt and the up or down key anywhere on a row.
//   tickers    what can still be drafted; queue has the rest ({ isLoading, error, change, reload })
//   myRound    the round you pick in next, or null
function QueuePanel({ tickers, queue, byTicker, roundOf, myRound, leagueId, children, onOpen }) {
  const listRef = useRef(null);
  const [said, setSaid] = useState('');
  // After a move, focus follows the row, so the same key can be pressed again.
  const refocus = useRef(null);
  useEffect(() => {
    const target = refocus.current;
    if (!target) return;
    refocus.current = null;
    const row = [...(listRef.current?.children ?? [])].find((li) => li.dataset.ticker === target.ticker);
    const wanted = row?.querySelector(`[data-move="${target.delta}"]`);
    const button = wanted && !wanted.disabled ? wanted : row?.querySelector('button:not([disabled])');
    button?.focus();
  });

  function move(ticker, delta) {
    const next = moved(tickers, ticker, delta);
    if (next === tickers) return;
    refocus.current = { ticker, delta };
    setSaid(`${ticker} is now number ${next.indexOf(ticker) + 1} of ${next.length}.`);
    queue.change(() => next);
  }

  function remove(ticker) {
    const index = tickers.indexOf(ticker);
    const neighbour = tickers[index + 1] ?? tickers[index - 1];
    if (neighbour) refocus.current = { ticker: neighbour, delta: 1 };
    setSaid(`${ticker} removed from your queue.`);
    queue.change(() => tickers.filter((t) => t !== ticker));
  }

  function onKeyDown(event, ticker) {
    if (!event.altKey || (event.key !== 'ArrowUp' && event.key !== 'ArrowDown')) return;
    event.preventDefault();
    move(ticker, event.key === 'ArrowUp' ? -1 : 1);
  }

  const upNext = myRound == null ? null : tickers.find((t) => roundOf(t)?.round === myRound.round);
  return (
    <>
      <div className="panel__head">
        <h2>My queue</h2>
        {tickers.length > 0 && <span className="muted small">{tickers.length} queued</span>}
      </div>
      {children}
      {queue.isLoading && <SkeletonText lines={3} />}
      {queue.error && tickers.length === 0 && (
        <ErrorState title="Could not load your queue" message={queue.error} onRetry={queue.reload} />
      )}
      {!queue.isLoading && !queue.error && tickers.length === 0 && (
        <p className="muted">
          Press <strong>Queue +</strong> on the stocks you want, best first. If your time runs out, the first one that fits the
          round is drafted for you.
        </p>
      )}
      {tickers.length > 0 && myRound && !upNext && (
        <p className="dr-hint">
          Nothing here fits your next pick ({myRound.label}). Add one, or a random stock is picked if time runs out.
        </p>
      )}
      <ol className="dr-queue" ref={listRef}>
        {tickers.map((ticker, i) => {
          const stock = byTicker.get(ticker);
          const round = roundOf(ticker);
          return (
            <li
              key={ticker}
              data-ticker={ticker}
              className={`dr-queue__row${ticker === upNext ? ' is-next' : ''}`}
              onKeyDown={(event) => onKeyDown(event, ticker)}
            >
              <span className="dr-queue__place" aria-hidden="true">
                {i + 1}
              </span>
              <div className="dr-queue__who">
                <StockLink leagueId={leagueId} ticker={ticker} onOpen={onOpen} className="mono strong" />
                <span className="muted small">
                  {round ? `Round ${round.round}` : ''}
                  {ticker === upNext ? ' · next for you' : ''}
                </span>
              </div>
              <span className="dr-queue__price">
                {i < LIVE_ROWS ? (
                  <LivePrice ticker={ticker} placeholder={formatPrice(stock?.lastClose) || '—'} />
                ) : (
                  formatPrice(stock?.lastClose)
                )}
              </span>
              <div className="dr-queue__actions">
                <button type="button" className="dr-icon" data-move="-1" aria-label={`Move ${ticker} up`} disabled={i === 0} onClick={() => move(ticker, -1)}>
                  ↑
                </button>
                <button
                  type="button"
                  className="dr-icon"
                  data-move="1"
                  aria-label={`Move ${ticker} down`}
                  disabled={i === tickers.length - 1}
                  onClick={() => move(ticker, 1)}
                >
                  ↓
                </button>
                <button type="button" className="dr-icon" aria-label={`Take ${ticker} out of your queue`} onClick={() => remove(ticker)}>
                  ×
                </button>
              </div>
            </li>
          );
        })}
      </ol>
      <p className="sr-only" role="status">
        {said}
      </p>
    </>
  );
}

export default QueuePanel;
