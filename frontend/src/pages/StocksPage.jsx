import { useAuth } from '../auth/useAuth.js';
import PriceRefreshPanel from '../components/PriceRefreshPanel.jsx';
import StockForm from '../components/StockForm.jsx';
import StockList from '../components/StockList.jsx';
import useStocks from '../hooks/useStocks.js';
import usePrices from '../hooks/usePrices.js';
import { paths } from '../routes/paths.js';
import { getOwners } from '../services/leagueService.js';
import { useEffect, useState } from 'react';

// The backend only shows the stock pool to signed-in users. Keying the pool by token gives
// each signed-in user a fresh list, so signing out and in as someone else never shows the
// previous user's data. Inside a league (leagueId set) each stock says which team drafted it.
function StocksPage({ leagueId = null }) {
  const { isSignedIn, isAdmin, token, expireSession } = useAuth();

  return isSignedIn ? (
    <StockPool key={token} token={token} isAdmin={isAdmin} onUnauthorized={expireSession} leagueId={leagueId} />
  ) : (
    <section className="welcome">
      <h1>Stock pool</h1>
      <p>Sign in to see the stock pool.</p>
    </section>
  );
}

// Layout only: stock data lives in useStocks, price data in usePrices.
// Only admins get the add form, the price refresh and the Edit/Delete buttons. Hiding them is a
// convenience: the backend still rejects a player's create, edit, delete or refresh with 403.
function StockPool({ token, isAdmin, onUnauthorized, leagueId }) {
  const { stocks, isLoading, error, actionError, addStock, editStock, removeStock } = useStocks(
    token,
    onUnauthorized,
  );
  const { pricesByStockId, status, refreshError, startRefresh } = usePrices(token, isAdmin, onUnauthorized);
  const [owners, setOwners] = useState({});
  const [ownerTeams, setOwnerTeams] = useState({});
  // Which team drafted each stock in the chosen league.
  useEffect(() => {
    if (leagueId == null) return;
    getOwners(leagueId, token)
      .then((rows) => {
        if (!Array.isArray(rows)) return;
        setOwners(Object.fromEntries(rows.map((r) => [r.ticker, r.teamName])));
        setOwnerTeams(Object.fromEntries(rows.map((r) => [r.ticker, r.teamId])));
      })
      .catch(() => {});
  }, [leagueId, token]);
  // In a league, tickers open the stock's page and owners their team's page.
  const inLeague = leagueId != null;
  const tickerTo = inLeague ? (ticker) => paths.stock(leagueId, ticker) : undefined;
  const ownerTo = inLeague ? (ticker) => (ownerTeams[ticker] != null ? paths.team(leagueId, ownerTeams[ticker]) : null) : undefined;

  return (
    <>
      <header className="page-header">
        <h1>Stock pool</h1>
        <p>Every S&amp;P 500 company, with its latest closing price.</p>
      </header>

      {isAdmin && (
        <div className="admin-grid">
          <section className="panel" aria-labelledby="add-stock-title">
            <h2 id="add-stock-title">Add a stock</h2>
            <StockForm onSubmit={addStock} />
          </section>
          <PriceRefreshPanel status={status} error={refreshError} onRefresh={startRefresh} />
        </div>
      )}

      {actionError && (
        <p role="alert" className="notice notice--error">
          {actionError}
        </p>
      )}
      {isLoading && (
        <p className="loading" aria-busy="true">
          Loading stocks…
        </p>
      )}
      {error && (
        <p role="alert" className="notice notice--error">
          Could not load stocks: {error}
        </p>
      )}
      {!isLoading && !error && (
        <StockList
          stocks={stocks}
          prices={pricesByStockId}
          owners={owners}
          tickerTo={tickerTo}
          ownerTo={ownerTo}
          onUpdate={isAdmin ? editStock : undefined}
          onDelete={isAdmin ? removeStock : undefined}
        />
      )}
    </>
  );
}

export default StocksPage;
