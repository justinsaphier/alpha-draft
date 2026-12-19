import { Fragment, useCallback, useState } from 'react';
import { Link } from 'react-router';
import { TeamName } from '../components/trades/pieces.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import LoadFailed from '../components/trades/LoadFailed.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import useTradeData from '../hooks/useTradeData.js';
import { paths } from '../routes/paths.js';
import { getTransactions } from '../services/tradeService.js';
import { formatDateTime } from '../utils/format.js';
import '../styles/trades.css';

const TYPES = { TRADE: 'Trade', PICKUP: 'Add / drop', VETO: 'Vetoed' };

// /leagues/:leagueId/transactions: every trade and pickup in the league, newest first.
function TransactionsPage({ leagueId, token, onUnauthorized }) {
  const [page, setPage] = useState(0);
  const load = useCallback(() => getTransactions(leagueId, page, token), [leagueId, page, token]);
  const { data, error, status, isLoading, reload } = useTradeData(load, onUnauthorized);

  if (isLoading && !data) return <PageSkeleton label="Loading transactions…" />;
  if (!data) return <LoadFailed leagueId={leagueId} title="Could not load transactions" status={status} message={error} onRetry={reload} />;

  const turning = data.page !== page && !error;
  return (
    <div className="trades">
      <header className="trades__head">
        <div>
          <h1>Transactions</h1>
          <p className="muted">Every trade and roster move in the league, newest first.</p>
        </div>
        <div className="trades__links">
          <Link className="button" to={paths.trades(leagueId)}>
            Trades
          </Link>
        </div>
      </header>
      {error && (
        <p role="alert" className="notice notice--error">
          Could not load that page: {error}{' '}
          <button type="button" className="text-link" onClick={reload}>
            Try again
          </button>
        </p>
      )}
      {data.total === 0 ? (
        <EmptyState title="No moves yet">Trades and add / drops are listed here as teams make them.</EmptyState>
      ) : (
        <ol className="log" aria-busy={turning}>
          {data.entries.map((entry) => (
            <Entry key={entry.id} leagueId={leagueId} entry={entry} />
          ))}
        </ol>
      )}
      {(data.page > 0 || data.hasMore) && (
        <nav className="trade-bar" aria-label="Transaction pages">
          <button type="button" className="button" disabled={data.page === 0 || turning} onClick={() => setPage(data.page - 1)}>
            Newer
          </button>
          <span className="muted small" role="status">
            Page {data.page + 1} of {Math.ceil(data.total / data.size)}
          </span>
          <button type="button" className="button" disabled={!data.hasMore || turning} onClick={() => setPage(data.page + 1)}>
            Older
          </button>
        </nav>
      )}
    </div>
  );
}

function Entry({ leagueId, entry }) {
  const isVeto = entry.type === 'VETO';
  return (
    <li className="log__entry">
      <div className="log__meta">
        <span className={`pill ${isVeto ? 'trade-pill--bad' : 'pill--locked'}`}>{TYPES[entry.type] ?? entry.type}</span>
        <time className="muted small" dateTime={entry.at}>
          {formatDateTime(entry.at)}
        </time>
      </div>
      <div className="log__text">
        {entry.type === 'PICKUP' ? (
          <p>
            <TeamName leagueId={leagueId} team={entry.team} /> added <Tickers leagueId={leagueId} tickers={[entry.add]} />
            {entry.viaWaivers && ' off waivers'} and dropped <Tickers leagueId={leagueId} tickers={[entry.drop]} />
          </p>
        ) : (
          <p>
            <TeamName leagueId={leagueId} team={entry.team} /> {isVeto ? 'offered' : 'traded'}{' '}
            <Tickers leagueId={leagueId} tickers={entry.swaps.map((swap) => swap.give.ticker)} />
            {entry.otherTeam && (
              <>
                {' to '}
                <TeamName leagueId={leagueId} team={entry.otherTeam} />
              </>
            )}
            {' for '}
            <Tickers leagueId={leagueId} tickers={entry.swaps.map((swap) => swap.get.ticker)} />
          </p>
        )}
        <p className="muted small">
          {isVeto ? (entry.reason ?? 'The commissioner stopped this trade.') : `Counts from ${entry.effectiveLabel}`}
        </p>
      </div>
    </li>
  );
}

function Tickers({ leagueId, tickers }) {
  return tickers.map((ticker, i) => (
    <Fragment key={ticker}>
      {i > 0 && ', '}
      <Link className="ticker-link mono strong" to={paths.stock(leagueId, ticker)}>
        {ticker}
      </Link>
    </Fragment>
  ));
}

export default TransactionsPage;
