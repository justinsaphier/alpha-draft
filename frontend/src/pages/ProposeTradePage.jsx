import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { useToast } from '../components/toast/useToast.js';
import { StockLine } from '../components/trades/pieces.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import LoadFailed from '../components/trades/LoadFailed.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import { refreshPendingTrades } from '../hooks/usePendingTrades.js';
import useTradeData from '../hooks/useTradeData.js';
import { parseId, paths } from '../routes/paths.js';
import { getTradeRosters, getTrades, proposeTrade } from '../services/tradeService.js';
import { botLeaning, formatReturn } from '../utils/trades.js';
import '../styles/trades.css';

const MAX_MESSAGE = 300;

// /leagues/:leagueId/trades/new?with=<teamId>[&counter=<tradeId>]. Every team holds one stock in each
// roster spot and trades swap like for like, so choosing a spot chooses both sides: an offer can't
// be unbalanced.
function ProposeTradePage({ leagueId, token, onUnauthorized }) {
  const [params, setParams] = useSearchParams();
  const counterId = parseId(params.get('counter'));
  const load = useCallback(async () => {
    const [desk, center] = await Promise.all([
      getTradeRosters(leagueId, token),
      counterId ? getTrades(leagueId, token) : null,
    ]);
    return { desk, original: center?.incoming.find((trade) => trade.id === counterId) ?? null };
  }, [leagueId, token, counterId]);
  const { data, error, status, isLoading, reload } = useTradeData(load, onUnauthorized);
  // null until the player touches a spot: until then a counter-offer shows the spots it answers.
  const [chosen, setChosen] = useState(null);
  const [message, setMessage] = useState('');
  const [reviewing, setReviewing] = useState(false);
  const [sending, setSending] = useState(false);
  const [sendError, setSendError] = useState(null);
  const navigate = useNavigate();
  const toast = useToast();
  const headingRef = useRef(null);

  // Moving between the two steps puts focus on the new step's heading, but not on first load.
  const shownStep = useRef(reviewing);
  useEffect(() => {
    if (shownStep.current !== reviewing) headingRef.current?.focus();
    shownStep.current = reviewing;
  }, [reviewing]);

  if (isLoading && !data) return <PageSkeleton label="Loading rosters…" />;
  if (!data) return <LoadFailed leagueId={leagueId} title="Could not load the rosters" status={status} message={error} onRetry={reload} />;

  const { desk, original } = data;
  const back = (
    <Link className="button" to={paths.trades(leagueId)}>
      Back to trades
    </Link>
  );
  const mine = desk.teams.find((row) => row.mine);
  if (!mine) {
    return (
      <EmptyState as="h1" title="You don’t have a team here" action={back}>
        Only teams in the league can trade.
      </EmptyState>
    );
  }
  if (!desk.window.open) {
    return (
      <EmptyState as="h1" title="Trading is closed" action={back}>
        {desk.window.reason}
      </EmptyState>
    );
  }

  const others = desk.teams.filter((row) => !row.mine);
  const partner = others.find((row) => row.team.id === parseId(params.get('with'))) ?? null;
  const spots = chosen ?? (original ? original.swaps.map((swap) => swap.spot) : []);
  const pairs = mine.stocks
    .map((give) => ({ spot: give.spot, give, get: partner?.stocks.find((stock) => stock.spot === give.spot) }))
    .filter((pair) => pair.get);
  const isLocked = (pair) => pair.give.inReview || pair.get.inReview;
  const swaps = pairs.filter((pair) => spots.includes(pair.spot) && !isLocked(pair));
  const isBot = partner?.team.bot ?? false;
  const ready = Boolean(partner?.canOffer) && swaps.length > 0;

  function pickPartner(event) {
    setParams(event.target.value ? { with: event.target.value } : {}, { replace: true });
    setChosen([]);
    setReviewing(false);
  }

  function toggle(spot) {
    setChosen(spots.includes(spot) ? spots.filter((s) => s !== spot) : [...spots, spot]);
    setReviewing(false);
  }

  async function send() {
    setSending(true);
    setSendError(null);
    try {
      const trade = await proposeTrade(
        leagueId,
        {
          toTeamId: partner.team.id,
          give: swaps.map((pair) => pair.give.ticker),
          get: swaps.map((pair) => pair.get.ticker),
          message: message.trim() || null,
          counterTo: original?.id ?? null,
        },
        token,
      );
      if (original) refreshPendingTrades(leagueId, token);
      if (trade.status === 'PROPOSED') {
        toast.success(`Offer sent to ${partner.team.name}.`);
        navigate(`${paths.trades(leagueId)}?tab=outgoing`);
        return;
      }
      // A bot answers at once, with its reason.
      const saidYes = trade.status !== 'REJECTED';
      toast[saidYes ? 'success' : 'info'](trade.reason, {
        title: `${partner.team.name} said ${saidYes ? 'yes' : 'no'}`,
        duration: 9000,
      });
      navigate(`${paths.trades(leagueId)}?tab=${trade.status === 'ACCEPTED' ? 'inReview' : 'history'}`);
    } catch (err) {
      setSendError(err.message);
      setSending(false);
    }
  }

  if (reviewing && ready) {
    return (
      <div className="trades">
        <header>
          <p className="eyebrow">Step 2 of 2</p>
          <h1 ref={headingRef} tabIndex={-1}>
            Your roster after the trade
          </h1>
          <p className="muted">
            If {partner.team.name} accepts{desk.reviewEnabled ? ' and the review passes' : ''}, this is your roster from{' '}
            {desk.window.label}.
          </p>
        </header>
        <RosterAfter stocks={mine.stocks} swaps={swaps} />
        {!isBot && (
          <div className="field">
            <label htmlFor="trade-message">Message to {partner.team.name} (optional)</label>
            <textarea
              id="trade-message"
              rows={3}
              maxLength={MAX_MESSAGE}
              value={message}
              onChange={(event) => setMessage(event.target.value)}
            />
            <span className="muted small">
              {message.length}/{MAX_MESSAGE}
            </span>
          </div>
        )}
        {original && <p className="notice">Sending this turns down {original.from.name}’s offer.</p>}
        {isBot && (
          <p className="notice">
            {partner.team.name} answers at once. If it says yes, the trade is final
            {desk.reviewEnabled ? ' after the review' : ''}.
          </p>
        )}
        {sendError && (
          <p role="alert" className="notice notice--error">
            {sendError}
          </p>
        )}
        <div className="trade-bar">
          <button type="button" className="button button--quiet" disabled={sending} onClick={() => setReviewing(false)}>
            Back
          </button>
          <button type="button" className="button button--primary" disabled={sending} onClick={send}>
            {sending ? 'Sending…' : 'Send offer'}
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="trades">
      <header className="trades__head">
        <div>
          <p className="eyebrow">Step 1 of 2</p>
          <h1 ref={headingRef} tabIndex={-1}>
            {original ? `Counter ${original.from.name}’s offer` : 'Propose a trade'}
          </h1>
          <p className="muted">Pick a team, then the roster spots to swap. Stocks trade one for one within the same spot.</p>
        </div>
        <div className="trades__links">{back}</div>
      </header>
      {error && (
        <p role="alert" className="notice notice--error">
          Could not refresh: {error}
        </p>
      )}
      {counterId && !original && (
        <p className="notice">The offer you were answering is no longer open. You can still send a new one.</p>
      )}

      <div className="field trade-partner">
        <label htmlFor="trade-partner">Trade with</label>
        <select id="trade-partner" value={partner?.team.id ?? ''} onChange={pickPartner}>
          <option value="">Choose a team</option>
          {others.map((row) => (
            <option key={row.team.id} value={row.team.id}>
              {row.team.name}
              {row.team.bot ? ' (bot)' : ''}
            </option>
          ))}
        </select>
      </div>
      {partner?.whyNot && <p className="notice">{partner.whyNot} Choose another team.</p>}

      {partner?.canOffer && (
        <fieldset className="trade-board">
          <legend>
            <span>You give</span>
            <span>You get from {partner.team.name}</span>
          </legend>
          {pairs.map((pair) => (
            <Pair
              key={pair.spot}
              leagueId={leagueId}
              pair={pair}
              isOn={swaps.includes(pair)}
              isLocked={isLocked(pair)}
              onToggle={() => toggle(pair.spot)}
            />
          ))}
        </fieldset>
      )}
      {isBot && partner.canOffer && <BotHint swaps={swaps} />}
      <div className="trade-bar">
        <span className="muted" role="status">
          {swaps.length === 0 ? 'Nothing picked yet' : `${swaps.length} for ${swaps.length}`}
        </span>
        <button type="button" className="button button--primary" disabled={!ready} onClick={() => setReviewing(true)}>
          Review offer
        </button>
      </div>
    </div>
  );
}

function noteFor(stock) {
  if (stock.inReview) return 'In a trade under review';
  return stock.arrivesLabel ? `Arrives ${stock.arrivesLabel}` : null;
}

// One roster spot: both teams' stocks, picked or left out together.
function Pair({ leagueId, pair, isOn, isLocked, onToggle }) {
  const { give, get } = pair;
  return (
    <label className={`trade-pair${isOn ? ' is-on' : ''}${isLocked ? ' is-locked' : ''}`}>
      <span className="trade-pair__spot">
        <input
          type="checkbox"
          checked={isOn}
          disabled={isLocked}
          onChange={onToggle}
          aria-label={`${give.spotLabel}: give ${give.ticker}, get ${get.ticker}`}
        />
        {give.spotLabel}
      </span>
      <StockLine leagueId={leagueId} stock={give} link={false} note={noteFor(give)} />
      <span className="trade-swap__arrow" aria-hidden="true">
        ⇄
      </span>
      <StockLine leagueId={leagueId} stock={get} link={false} note={noteFor(get)} />
    </label>
  );
}

function BotHint({ swaps }) {
  const leaning = botLeaning(swaps);
  return (
    <p className="notice" aria-live="polite">
      {leaning
        ? `You offer ${formatReturn(leaning.offered)} over 3 months for ${formatReturn(leaning.asked)}. This bot will probably ${leaning.likely ? 'accept' : 'decline'}.`
        : 'Bots answer at once, by comparing 3-month returns.'}{' '}
      You get one offer per bot each month.
    </p>
  );
}

function RosterAfter({ stocks, swaps }) {
  return (
    <div className="panel table-wrap">
      <table className="trade-roster">
        <thead>
          <tr>
            <th scope="col">Spot</th>
            <th scope="col">Now</th>
            <th scope="col">After</th>
          </tr>
        </thead>
        <tbody>
          {stocks.map((stock) => {
            const swap = swaps.find((pair) => pair.spot === stock.spot);
            return (
              <tr key={stock.spot} className={swap ? 'is-changed' : undefined}>
                <th scope="row">{stock.spotLabel}</th>
                <td className="mono">{stock.ticker}</td>
                <td>
                  <span className="mono strong">{swap ? swap.get.ticker : stock.ticker}</span>{' '}
                  <span className="muted small">{swap ? swap.get.name : 'no change'}</span>
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}

export default ProposeTradePage;
