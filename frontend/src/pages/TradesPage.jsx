import { useCallback, useId, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { useToast } from '../components/toast/useToast.js';
import TradeCard from '../components/trades/TradeCard.jsx';
import TradeDialog from '../components/trades/TradeDialog.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import LoadFailed from '../components/trades/LoadFailed.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import { refreshPendingTrades } from '../hooks/usePendingTrades.js';
import useTradeData from '../hooks/useTradeData.js';
import { paths } from '../routes/paths.js';
import { acceptTrade, cancelTrade, getTrades, rejectTrade, vetoTrade } from '../services/tradeService.js';
import { formatDateTime } from '../utils/format.js';
import '../styles/trades.css';

const EMPTY = {
  incoming: ['No offers waiting', 'When another team offers you a trade, it lands here for you to accept or reject.'],
  outgoing: ['No offers out', 'Offers you send wait here until the other team answers.'],
  inReview: ['Nothing in review', 'Accepted trades wait here for 24 hours when the league reviews trades.'],
  history: ['No past offers', 'Offers that were accepted, rejected or expired are kept here.'],
  league: ['No trades yet', 'Every completed trade in the league shows up here.'],
};

function tabsFor(data, wanted) {
  const plays = data.myTeamId != null;
  return [
    plays && { id: 'incoming', label: 'Incoming', count: data.incoming.length },
    plays && { id: 'outgoing', label: 'Outgoing', count: data.outgoing.length },
    (data.inReview.length > 0 || wanted === 'inReview') && { id: 'inReview', label: 'In review', count: data.inReview.length },
    { id: 'league', label: 'League trades' },
    plays && { id: 'history', label: 'My history' },
  ].filter(Boolean);
}

// /leagues/:leagueId/trades: offers waiting for you, the ones you sent, and the league's trades.
function TradesPage({ leagueId, token, onUnauthorized }) {
  const load = useCallback(() => getTrades(leagueId, token), [leagueId, token]);
  const { data, error, status, isLoading, reload } = useTradeData(load, onUnauthorized);
  const [params, setParams] = useSearchParams();
  const [asking, setAsking] = useState(null);
  const [reason, setReason] = useState('');
  const toast = useToast();
  const panelRef = useRef(null);
  const baseId = useId();

  if (isLoading && !data) return <PageSkeleton label="Loading trades…" />;
  if (!data) return <LoadFailed leagueId={leagueId} title="Could not load trades" status={status} message={error} onRetry={reload} />;

  const { window: rules, myTeamId } = data;
  const tabs = tabsFor(data, params.get('tab'));
  const active = tabs.find((tab) => tab.id === params.get('tab')) ?? tabs[0];
  const open = (id) => setParams({ tab: id }, { replace: true });

  function onTabKey(event) {
    const at = tabs.indexOf(active);
    const next = {
      ArrowRight: tabs[(at + 1) % tabs.length],
      ArrowLeft: tabs[(at - 1 + tabs.length) % tabs.length],
      Home: tabs[0],
      End: tabs[tabs.length - 1],
    }[event.key];
    if (!next) return;
    event.preventDefault();
    open(next.id);
    document.getElementById(`${baseId}-${next.id}`)?.focus();
  }

  function ask(action, trade) {
    setReason('');
    setAsking({ action, trade });
  }

  async function answer() {
    const { action, trade } = asking;
    if (action === 'accept') {
      const done = await acceptTrade(leagueId, trade.id, token);
      toast.success(
        done.status === 'ACCEPTED'
          ? `Accepted. The commissioner has 24 hours to review it, then it counts from ${done.effectiveLabel}.`
          : `Trade complete. Your new roster counts from ${done.effectiveLabel}.`,
      );
    } else if (action === 'reject') {
      await rejectTrade(leagueId, trade.id, token);
      toast.info(`You turned down ${trade.from.name}'s offer.`);
    } else if (action === 'cancel') {
      await cancelTrade(leagueId, trade.id, token);
      toast.info(`Your offer to ${trade.to.name} was withdrawn.`);
    } else {
      await vetoTrade(leagueId, trade.id, reason.trim() || null, token);
      toast.success('Trade vetoed. Both teams keep their stocks.');
    }
  }

  async function confirm() {
    try {
      await answer();
    } catch (err) {
      // Someone may have got there first: show the list as it is now behind the message.
      reload();
      throw err;
    }
    setAsking(null);
    refreshPendingTrades(leagueId, token);
    await reload();
    panelRef.current?.focus();
  }

  function actionsFor(trade) {
    if (trade.canAnswer) {
      return (
        <>
          <button type="button" className="button button--primary" onClick={() => ask('accept', trade)}>
            Accept
          </button>
          {rules.open && (
            <Link className="button" to={`${paths.proposeTrade(leagueId, trade.from.id)}&counter=${trade.id}`}>
              Counter
            </Link>
          )}
          <button type="button" className="button button--danger" onClick={() => ask('reject', trade)}>
            Reject
          </button>
        </>
      );
    }
    if (trade.canCancel) {
      return (
        <button type="button" className="button" onClick={() => ask('cancel', trade)}>
          Withdraw offer
        </button>
      );
    }
    if (trade.canVeto) {
      return (
        <button type="button" className="button button--danger" onClick={() => ask('veto', trade)}>
          Veto
        </button>
      );
    }
    return null;
  }

  const shown = data[active.id];
  const [emptyTitle, emptyText] = EMPTY[active.id];
  const canPropose = myTeamId != null && rules.open;
  return (
    <div className="trades">
      <header className="trades__head">
        <div>
          <h1>Trades</h1>
          <p className="muted">
            {rules.open
              ? `A trade agreed now counts from ${rules.label}. Trading closes ${formatDateTime(rules.deadline)}.`
              : rules.reason}
          </p>
        </div>
        <div className="trades__links">
          {canPropose && (
            <Link className="button button--primary" to={paths.proposeTrade(leagueId)}>
              Propose a trade
            </Link>
          )}
          {myTeamId != null && (
            <Link className="button" to={paths.moves(leagueId)}>
              Add / drop
            </Link>
          )}
          <Link className="button" to={paths.transactions(leagueId)}>
            Transactions
          </Link>
        </div>
      </header>
      {error && (
        <p role="alert" className="notice notice--error">
          Could not refresh: {error}
        </p>
      )}

      <div className="trade-tabs" role="tablist" aria-label="Trades" onKeyDown={onTabKey}>
        {tabs.map((tab) => (
          <button
            key={tab.id}
            id={`${baseId}-${tab.id}`}
            type="button"
            role="tab"
            aria-selected={tab === active}
            aria-controls={`${baseId}-panel`}
            tabIndex={tab === active ? 0 : -1}
            className={`trade-tab${tab === active ? ' is-active' : ''}`}
            onClick={() => open(tab.id)}
          >
            {tab.label}
            {tab.count > 0 && <span className="count-badge">{tab.count}</span>}
          </button>
        ))}
      </div>

      <section
        ref={panelRef}
        id={`${baseId}-panel`}
        role="tabpanel"
        aria-labelledby={`${baseId}-${active.id}`}
        tabIndex={-1}
        className="trades__list"
      >
        {shown.length === 0 && <EmptyState title={emptyTitle}>{emptyText}</EmptyState>}
        {shown.map((trade) => (
          <TradeCard key={trade.id} leagueId={leagueId} trade={trade} myTeamId={myTeamId} actions={actionsFor(trade)} />
        ))}
      </section>

      {asking && (
        <TradeDialog
          action={asking.action}
          trade={asking.trade}
          reason={reason}
          onReason={setReason}
          onConfirm={confirm}
          onClose={() => setAsking(null)}
        />
      )}
    </div>
  );
}

export default TradesPage;
