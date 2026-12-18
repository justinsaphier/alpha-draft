import { useMemo, useState } from 'react';
import { useAuth } from '../auth/useAuth.js';
import PriceRefreshPanel from '../components/PriceRefreshPanel.jsx';
import StockForm from '../components/StockForm.jsx';
import StockList from '../components/StockList.jsx';
import { useToast } from '../components/toast/useToast.js';
import ErrorState from '../components/ui/ErrorState.jsx';
import { Skeleton } from '../components/ui/Skeleton.jsx';
import useOwners from '../hooks/useOwners.js';
import usePrices from '../hooks/usePrices.js';
import useStocks from '../hooks/useStocks.js';
import { LiveBadge } from '../live/index.js';
import { useLeagueContext } from '../routes/useLeagueContext.js';
import { formatTradeDate } from '../utils/format.js';
import '../styles/stocks.css';

// The stock pool: every stock, how it has done, and inside a league (leagueId set) who has it.
// The backend only shows it to signed-in users. Keying the pool by token gives each signed-in user a
// fresh list, so signing out and in as someone else never shows the previous user's data.
function StocksPage({ leagueId = null }) {
  const { isSignedIn, isAdmin, token, expireSession } = useAuth();
  if (!isSignedIn) {
    return (
      <section className="welcome">
        <h1>Stock pool</h1>
        <p>Sign in to see the stock pool.</p>
      </section>
    );
  }
  const Pool = leagueId == null ? StockPool : LeaguePool;
  return <Pool key={token} token={token} isAdmin={isAdmin} onUnauthorized={expireSession} leagueId={leagueId} />;
}

const ROSTERS_OPEN = ['PRESEASON', 'IN_SEASON'];

function LeaguePool(props) {
  const { league } = useLeagueContext();
  const status = league?.status;
  return (
    <StockPool
      {...props}
      // Before the draft nobody owns anything, so owners would only be noise.
      hasRosters={status != null && status !== 'REGISTRATION'}
      isDrafting={status === 'DRAFTING'}
      canAdd={league?.myStatus === 'ACCEPTED' && ROSTERS_OPEN.includes(status)}
    />
  );
}

function StockPool({ token, isAdmin, onUnauthorized, leagueId, hasRosters = false, isDrafting = false, canAdd = false }) {
  const { stocks, isLoading, error, actionError, reload, addStock, editStock, removeStock } = useStocks(token, onUnauthorized);
  const { statsByStockId, status, refreshError, startRefresh } = usePrices(token, isAdmin, onUnauthorized);
  const { ownersByTicker, error: ownersError, reload: reloadOwners } = useOwners(hasRosters ? leagueId : null, token, isDrafting);
  const [managing, setManaging] = useState(false);
  const toast = useToast();

  const rows = useMemo(
    () => stocks.map((stock) => ({ ...statsByStockId[stock.id], ...stock, owner: ownersByTicker?.[stock.ticker] ?? null })),
    [stocks, statsByStockId, ownersByTicker],
  );
  // The pool is priced on one day, the latest any stock has.
  const pricedOn = useMemo(
    () => Object.values(statsByStockId).reduce((latest, row) => (row.lastCloseDate > latest ? row.lastCloseDate : latest), ''),
    [statsByStockId],
  );

  async function add(stock) {
    await addStock(stock);
    toast.success(`${stock.ticker} is in the pool.`);
  }

  return (
    <>
      <header className="page-header">
        <div className="title-with-badge">
          <h1>Stock pool</h1>
          <LiveBadge />
        </div>
        <p>
          Every S&amp;P 500 company{leagueId == null ? '' : ', and who has it in this league'}.
          {pricedOn && ` Returns run to the close on ${formatTradeDate(pricedOn)}.`}
        </p>
      </header>

      {isAdmin && (
        <div className="manage-pool">
          <button
            type="button"
            className="button button--small"
            aria-expanded={managing}
            aria-controls="manage-pool-tools"
            onClick={() => setManaging(!managing)}
          >
            Manage pool
          </button>
          {managing && (
            <div id="manage-pool-tools" className="admin-grid">
              <section className="panel" aria-labelledby="add-stock-title">
                <h2 id="add-stock-title">Add a stock</h2>
                <StockForm onSubmit={add} />
                <p className="panel__text">While this is open, every stock below also has Edit and Delete.</p>
              </section>
              <PriceRefreshPanel status={status} error={refreshError} onRefresh={startRefresh} />
            </div>
          )}
        </div>
      )}

      {actionError && (
        <p role="alert" className="notice notice--error">
          {actionError}
        </p>
      )}
      {ownersError && (
        <p role="alert" className="notice notice--error">
          Could not load who owns what: {ownersError}
          <button type="button" className="link" onClick={reloadOwners}>
            Try again
          </button>
        </p>
      )}
      {isLoading && <PoolSkeleton />}
      {error && <ErrorState title="Could not load stocks" message={error} onRetry={reload} />}
      {!isLoading && !error && (
        <StockList
          rows={rows}
          leagueId={leagueId}
          token={token}
          showOwners={ownersByTicker != null}
          canAdd={canAdd && ownersByTicker != null}
          onUpdate={managing ? editStock : undefined}
          onDelete={managing ? removeStock : undefined}
        />
      )}
    </>
  );
}

function PoolSkeleton() {
  return (
    <div className="pool-skeleton" role="status">
      <span className="sr-only">Loading stocks…</span>
      {Array.from({ length: 10 }, (_, i) => (
        <Skeleton key={i} height={40} />
      ))}
    </div>
  );
}

export default StocksPage;
