import { useCallback, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { useToast } from '../components/toast/useToast.js';
import ConfirmDialog from '../components/trades/ConfirmDialog.jsx';
import { Return, StockLine } from '../components/trades/pieces.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import LoadFailed from '../components/trades/LoadFailed.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import useTradeData from '../hooks/useTradeData.js';
import { paths } from '../routes/paths.js';
import { addStock, cancelClaim, claimStock, getFreeAgents } from '../services/tradeService.js';
import { formatDateTime, formatPrice } from '../utils/format.js';
import '../styles/trades.css';

const PAGE_SIZE = 25;

// /leagues/:leagueId/moves?add=<ticker>: pick up a stock nobody holds and drop the one you have in
// the same roster spot, or claim a stock that is on waivers.
function MovesPage({ leagueId, token, onUnauthorized }) {
  const load = useCallback(() => getFreeAgents(leagueId, token), [leagueId, token]);
  const { data, error, status, isLoading, reload } = useTradeData(load, onUnauthorized);
  const [params, setParams] = useSearchParams();
  const [confirming, setConfirming] = useState(false);
  const [withdrawing, setWithdrawing] = useState(null);
  const toast = useToast();

  if (isLoading && !data) return <PageSkeleton label="Loading free agents…" />;
  if (!data) return <LoadFailed leagueId={leagueId} title="Could not load free agents" status={status} message={error} onRetry={reload} />;

  const back = (
    <Link className="button" to={paths.trades(leagueId)}>
      Trades
    </Link>
  );
  if (!data.window.open) {
    return (
      <EmptyState as="h1" title="Add / drop is closed" action={back}>
        {data.window.reason}
      </EmptyState>
    );
  }

  const wanted = (params.get('add') ?? '').trim().toUpperCase();
  const adding = data.stocks.find((stock) => stock.ticker === wanted) ?? null;
  const dropping = (adding && data.roster.find((stock) => stock.spot === adding.spot)) ?? null;
  const hasTeam = data.roster.length > 0;
  const choose = (ticker) => setParams(ticker ? { add: ticker } : {}, { replace: true });

  async function move() {
    try {
      if (adding.waiversUntil) {
        await claimStock(leagueId, adding.ticker, dropping.ticker, token);
        toast.success(`Claim placed for ${adding.ticker}. It settles ${formatDateTime(adding.waiversUntil)}.`);
      } else {
        const done = await addStock(leagueId, adding.ticker, dropping.ticker, token);
        toast.success(`${done.add} is yours from ${done.effectiveLabel}. ${done.drop} was dropped.`);
      }
    } catch (err) {
      reload();
      throw err;
    }
    setConfirming(false);
    choose(null);
    await reload();
  }

  async function withdraw() {
    await cancelClaim(leagueId, withdrawing.id, token);
    toast.info(`Your claim for ${withdrawing.add} was withdrawn.`);
    setWithdrawing(null);
    await reload();
  }

  return (
    <div className="trades">
      <header className="trades__head">
        <div>
          <h1>Add / drop</h1>
          <p className="muted">
            Pick up a stock nobody has. From {data.window.label} it takes over the roster spot, and the call, of the stock
            you drop.
          </p>
          {hasTeam && (
            <p className="trades__status">
              {data.addsPerMonth === 0
                ? 'This league doesn’t allow free-agent adds.'
                : `${data.addsLeft} of ${data.addsPerMonth} ${data.addsPerMonth === 1 ? 'add' : 'adds'} left for ${data.window.label}`}
            </p>
          )}
        </div>
        <div className="trades__links">{back}</div>
      </header>
      {error && (
        <p role="alert" className="notice notice--error">
          Could not refresh: {error}
        </p>
      )}
      {wanted && !adding && (
        <p className="notice">
          {wanted} isn’t a free agent. If another team holds it,{' '}
          <Link className="text-link" to={paths.proposeTrade(leagueId)}>
            offer them a trade
          </Link>
          .
        </p>
      )}

      {adding && hasTeam && (
        <Move
          leagueId={leagueId}
          adding={adding}
          dropping={dropping}
          month={dropping?.arrivesLabel ?? data.window.label}
          canAdd={data.addsLeft > 0}
          onClear={() => choose(null)}
          onMove={() => setConfirming(true)}
        />
      )}
      {data.claims.length > 0 && <Claims claims={data.claims} onWithdraw={setWithdrawing} />}
      <FreeAgents
        leagueId={leagueId}
        stocks={data.stocks}
        spots={data.spots}
        chosen={adding?.ticker}
        hasTeam={hasTeam}
        canAdd={data.addsLeft > 0}
        onChoose={(ticker) => {
          choose(ticker);
          window.scrollTo({ top: 0 });
        }}
      />

      {confirming && adding && dropping && (
        <ConfirmDialog
          title={adding.waiversUntil ? `Claim ${adding.ticker}?` : `Add ${adding.ticker} and drop ${dropping.ticker}?`}
          confirmLabel={adding.waiversUntil ? 'Confirm claim' : 'Confirm move'}
          onConfirm={move}
          onClose={() => setConfirming(false)}
        >
          <p>
            {adding.waiversUntil
              ? `If you win, you drop ${dropping.ticker} and it uses one of your adds. You can withdraw the claim until it settles.`
              : `This uses one of your adds and can’t be undone. ${dropping.ticker} goes on waivers for 48 hours, where any team can claim it.`}
          </p>
        </ConfirmDialog>
      )}
      {withdrawing && (
        <ConfirmDialog
          title={`Withdraw your claim for ${withdrawing.add}?`}
          confirmLabel="Withdraw claim"
          cancelLabel="Keep it"
          tone="danger"
          onConfirm={withdraw}
          onClose={() => setWithdrawing(null)}
        >
          <p>You can claim it again while it is still on waivers.</p>
        </ConfirmDialog>
      )}
    </div>
  );
}

function Move({ leagueId, adding, dropping, month, canAdd, onClear, onMove }) {
  return (
    <section className="panel move-panel" aria-label="Your move">
      <div className="move-panel__sides">
        <div>
          <h2>Add</h2>
          <StockLine leagueId={leagueId} stock={adding} />
        </div>
        <div>
          <h2>Drop</h2>
          {dropping ? (
            <StockLine leagueId={leagueId} stock={dropping} note={`Your ${dropping.spotLabel} stock`} />
          ) : (
            <p>You have no stock in this spot.</p>
          )}
        </div>
      </div>
      <p className="notice">
        {adding.waiversUntil
          ? `${adding.ticker} is on waivers until ${formatDateTime(adding.waiversUntil)}. Place a claim: the team lowest in the standings gets it.`
          : `Takes effect for ${month}. The month being played now is not affected.`}
      </p>
      {dropping?.inReview && (
        <p className="notice notice--error">{dropping.ticker} is in a trade that is still in review, so you can’t drop it.</p>
      )}
      {!canAdd && <p className="notice">You have no adds left this month.</p>}
      <div className="trade-bar">
        <button type="button" className="button button--quiet" onClick={onClear}>
          Clear
        </button>
        <button
          type="button"
          className="button button--primary"
          disabled={!dropping || dropping.inReview || !canAdd}
          onClick={onMove}
        >
          {adding.waiversUntil ? 'Place claim' : `Add ${adding.ticker}, drop ${dropping?.ticker ?? ''}`}
        </button>
      </div>
    </section>
  );
}

const CLAIM_LABELS = { PENDING: 'Waiting', WON: 'Won', LOST: 'Missed out', CANCELLED: 'Withdrawn' };
const CLAIM_TONES = { PENDING: 'pill--open', WON: 'trade-pill--done' };

function Claims({ claims, onWithdraw }) {
  return (
    <section className="panel" aria-labelledby="claims-title">
      <h2 id="claims-title">Your waiver claims</h2>
      <ul className="claim-list">
        {claims.map((claim) => (
          <li key={claim.id}>
            <div className="grow">
              <p>
                Add <span className="mono strong">{claim.add}</span>, drop <span className="mono strong">{claim.drop}</span>
              </p>
              <p className="muted small">
                {claim.status === 'PENDING'
                  ? `Settles ${formatDateTime(claim.settlesAt)}`
                  : (claim.reason ?? formatDateTime(claim.settlesAt))}
              </p>
            </div>
            <span className={`pill ${CLAIM_TONES[claim.status] ?? 'pill--locked'}`}>{CLAIM_LABELS[claim.status]}</span>
            {claim.status === 'PENDING' && (
              <button
                type="button"
                className="button"
                aria-label={`Withdraw claim for ${claim.add}`}
                onClick={() => onWithdraw(claim)}
              >
                Withdraw
              </button>
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}

function FreeAgents({ leagueId, stocks, spots, chosen, hasTeam, canAdd, onChoose }) {
  const [query, setQuery] = useState('');
  const [spot, setSpot] = useState('');
  const [limit, setLimit] = useState(PAGE_SIZE);
  const text = query.trim().toLowerCase();
  const matches = stocks.filter(
    (stock) =>
      (spot === '' || stock.spot === Number(spot)) &&
      (stock.ticker.toLowerCase().includes(text) || (stock.name ?? '').toLowerCase().includes(text)),
  );
  const labels = new Map(spots.map((option) => [option.spot, option.label]));

  return (
    <section className="panel" aria-labelledby="free-agents-title">
      <h2 id="free-agents-title">Free agents</h2>
      <div className="move-filters">
        <div className="field">
          <label htmlFor="free-agent-search">Search</label>
          <input
            id="free-agent-search"
            type="search"
            placeholder="Ticker or company"
            value={query}
            onChange={(event) => {
              setQuery(event.target.value);
              setLimit(PAGE_SIZE);
            }}
          />
        </div>
        <div className="field">
          <label htmlFor="free-agent-spot">Roster spot</label>
          <select
            id="free-agent-spot"
            value={spot}
            onChange={(event) => {
              setSpot(event.target.value);
              setLimit(PAGE_SIZE);
            }}
          >
            <option value="">All spots</option>
            {spots.map((option) => (
              <option key={option.spot} value={option.spot}>
                {option.label}
              </option>
            ))}
          </select>
        </div>
      </div>
      <p className="muted small" role="status">
        {matches.length === 0
          ? 'No free agents match. Try another search or spot.'
          : `${matches.length} ${matches.length === 1 ? 'stock' : 'stocks'}`}
      </p>
      <ul className="free-agents">
        {matches.slice(0, limit).map((stock) => (
          <li key={stock.ticker} className={stock.ticker === chosen ? 'is-on' : undefined}>
            <div className="grow">
              <Link className="ticker-link mono strong trade-stock__ticker" to={paths.stock(leagueId, stock.ticker)}>
                {stock.ticker}
              </Link>{' '}
              <span className="trade-stock__name">{stock.name}</span>
              <p className="muted small">{labels.get(stock.spot)}</p>
              {stock.waiversUntil && <p className="waiver-note">On waivers until {formatDateTime(stock.waiversUntil)}</p>}
            </div>
            <div className="free-agents__numbers">
              <span className="mono">{formatPrice(stock.price) || '—'}</span>
              <Return value={stock.return1m} label="1M" />
            </div>
            {hasTeam && (
              <button
                type="button"
                className="button"
                disabled={!canAdd}
                aria-label={`${stock.waiversUntil ? 'Claim' : 'Add'} ${stock.ticker}`}
                onClick={() => onChoose(stock.ticker)}
              >
                {stock.waiversUntil ? 'Claim' : 'Add'}
              </button>
            )}
          </li>
        ))}
      </ul>
      {matches.length > limit && (
        <button type="button" className="button" onClick={() => setLimit(limit + PAGE_SIZE)}>
          Show more
        </button>
      )}
    </section>
  );
}

export default MovesPage;
