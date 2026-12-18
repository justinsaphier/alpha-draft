import { useMemo } from 'react';
import { LiveBadge, LivePrice } from '../../live/index.js';
import { formatPrice } from '../../utils/format.js';
import { formatReturn, toneOf } from '../../utils/stockMath.js';
import ErrorState from '../ui/ErrorState.jsx';
import { SkeletonText } from '../ui/Skeleton.jsx';
import { matches, roundOfSector, sortStocks } from './draftMath.js';
import StockLink from './StockLink.jsx';

// Every row on screen follows a live price, and the server streams about 50 stocks at once, shared by
// everyone. So the list comes in pages.
const PAGE_SIZE = 20;
const ALL = 'all';

const SORTS = [
  ['ticker', 'Ticker, A to Z'],
  ['name', 'Company, A to Z'],
  ['closeHigh', 'Last close, highest first'],
  ['closeLow', 'Last close, lowest first'],
  ['month', 'Best past month'],
];

// The stocks nobody has drafted. Opens on the round the player picks in next. Sorting uses the last
// stored close, so live prices never make rows jump.
//   view       { search, sort, round, page }; round null means "my next round"
//   canQueue   false for someone without a team
//   turnRound  the round being picked now when it is the player's turn, else null
function AvailableStocks({
  pool, rounds, taken, myRound, currentRound, doneRounds, view, onView, queued, canQueue, turnRound, leagueId,
  searchRef, onOpen, onQueue, onDraft,
}) {
  const round = view.round ?? myRound ?? currentRound ?? ALL;
  const { search, sort } = view;
  const found = useMemo(() => {
    const open = pool.stocks
      .filter((s) => !taken.has(s.ticker))
      .map((s) => ({ ...s, round: roundOfSector(rounds, s.sector)?.round ?? null }));
    const wanted = open.filter((s) => matches(s, search));
    const rows = round === ALL ? wanted : wanted.filter((s) => s.round === round);
    return { rows: sortStocks(rows, sort), elsewhere: wanted.length - rows.length };
  }, [pool.stocks, taken, rounds, round, search, sort]);

  const pages = Math.max(1, Math.ceil(found.rows.length / PAGE_SIZE));
  const page = Math.min(view.page, pages - 1);
  const rows = found.rows.slice(page * PAGE_SIZE, (page + 1) * PAGE_SIZE);
  const change = (patch) => onView({ ...view, page: 0, ...patch });

  return (
    <>
      <div className="panel__head">
        <h2>Available stocks</h2>
        <LiveBadge />
      </div>
      <div className="dr-filters">
        <input
          ref={searchRef}
          type="search"
          aria-label="Search stocks"
          placeholder="Search ticker or company"
          value={search}
          onChange={(e) => change({ search: e.target.value })}
        />
        <select aria-label="Round" value={round} onChange={(e) => change({ round: e.target.value === ALL ? ALL : Number(e.target.value) })}>
          {rounds.map((r) => (
            <option key={r.round} value={r.round}>
              {`Round ${r.round}: ${r.label}${r.round === currentRound ? ' (now)' : ''}`}
            </option>
          ))}
          <option value={ALL}>Every round</option>
        </select>
        <select aria-label="Sort by" value={sort} onChange={(e) => change({ sort: e.target.value })}>
          {SORTS.map(([id, label]) => (
            <option key={id} value={id}>
              {label}
            </option>
          ))}
        </select>
      </div>

      {pool.isLoading && pool.stocks.length === 0 && (
        <div role="status">
          <span className="sr-only">Loading the stocks…</span>
          <SkeletonText lines={8} />
        </div>
      )}
      {pool.error && pool.stocks.length === 0 && (
        <ErrorState title="Could not load the stocks" message={pool.error} onRetry={pool.reload} />
      )}
      {pool.stocks.length > 0 && rows.length === 0 && (
        <div className="dr-none">
          <p>{search.trim() ? `No available stock matches “${search.trim()}” here.` : 'Nothing is left here.'}</p>
          {search.trim() && found.elsewhere > 0 && (
            <button type="button" className="button button--small" onClick={() => change({ round: ALL })}>
              See {found.elsewhere} in other rounds
            </button>
          )}
        </div>
      )}

      <ul className="dr-stocks">
        {rows.map((stock) => (
          <StockRow
            key={stock.ticker}
            stock={stock}
            leagueId={leagueId}
            showRound={round === ALL}
            isQueued={queued.has(stock.ticker)}
            canQueue={canQueue && !doneRounds.has(stock.round)}
            canDraft={turnRound != null && stock.round === turnRound}
            onOpen={onOpen}
            onQueue={onQueue}
            onDraft={onDraft}
          />
        ))}
      </ul>

      {pages > 1 && (
        <div className="dr-pages">
          <button type="button" className="button button--small" disabled={page === 0} onClick={() => onView({ ...view, page: page - 1 })}>
            Previous
          </button>
          <span className="muted small" aria-live="polite">
            {page * PAGE_SIZE + 1}–{page * PAGE_SIZE + rows.length} of {found.rows.length}
          </span>
          <button type="button" className="button button--small" disabled={page === pages - 1} onClick={() => onView({ ...view, page: page + 1 })}>
            Next
          </button>
        </div>
      )}
    </>
  );
}

function StockRow({ stock, leagueId, showRound, isQueued, canQueue, canDraft, onOpen, onQueue, onDraft }) {
  const { ticker } = stock;
  return (
    <li className="dr-stock">
      <StockLink leagueId={leagueId} ticker={ticker} onOpen={onOpen} className="dr-stock__who">
        <span className="dr-stock__top">
          <span className="mono strong">{ticker}</span> <span className="dr-stock__name">{stock.name}</span>
        </span>{' '}
        <span className="dr-stock__sector">
          {showRound && stock.round ? `Round ${stock.round} · ` : ''}
          {stock.sector}
        </span>
      </StockLink>
      <div className="dr-stock__numbers">
        <LivePrice ticker={ticker} showPercent placeholder={formatPrice(stock.lastClose) || '—'} />
        {stock.month != null && (
          <span className="dr-stock__month">
            <span className={toneOf(stock.month)}>{formatReturn(stock.month)}</span> past month
          </span>
        )}
      </div>
      <div className="dr-stock__actions">
        {canQueue && (
          <button
            type="button"
            className="button button--small"
            aria-label={isQueued ? `Remove ${ticker} from your queue` : `Add ${ticker} to your queue`}
            onClick={() => onQueue(ticker)}
          >
            {isQueued ? 'Queued ✓' : 'Queue +'}
          </button>
        )}
        {canDraft && (
          <button type="button" className="button button--small button--primary" aria-label={`Draft ${ticker}`} onClick={() => onDraft(ticker)}>
            Draft
          </button>
        )}
      </div>
    </li>
  );
}

export default AvailableStocks;
