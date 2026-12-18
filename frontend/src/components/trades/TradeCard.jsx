import { formatDateTime } from '../../utils/format.js';
import { TRADE_STATUS_LABELS } from '../../utils/trades.js';
import { StockLine, TeamName, TimeLeft } from './pieces.jsx';

const TONES = { PROPOSED: 'pill--open', ACCEPTED: 'pill--open', EXECUTED: 'trade-pill--done', VETOED: 'trade-pill--bad' };

// One trade, spot by spot, seen from myTeamId's side when that team is in it (their stocks on the
// left as "You give"). Actions are the buttons the page puts at the bottom.
function TradeCard({ leagueId, trade, myTeamId, actions }) {
  const isProposer = trade.from.id === myTeamId;
  const isPartner = trade.to.id === myTeamId;
  const left = isPartner ? trade.to : trade.from;
  const right = isPartner ? trade.from : trade.to;
  const mine = isProposer || isPartner;
  const title = isPartner ? `Offer from ${trade.from.name}` : isProposer ? `Offer to ${trade.to.name}` : `${trade.from.name} and ${trade.to.name}`;

  return (
    <article className="trade-card" aria-label={title}>
      <header className="trade-card__head">
        <h3 className="trade-card__title">
          {mine ? (
            <>
              {isPartner ? 'From' : 'To'} <TeamName leagueId={leagueId} team={right} />
            </>
          ) : (
            <>
              <TeamName leagueId={leagueId} team={trade.from} /> and <TeamName leagueId={leagueId} team={trade.to} />
            </>
          )}
        </h3>
        <span className={`pill ${TONES[trade.status] ?? 'pill--locked'}`}>{TRADE_STATUS_LABELS[trade.status] ?? trade.status}</span>
      </header>

      <div className="trade-swaps">
        <div className="trade-swaps__sides" aria-hidden="true">
          <span>{mine ? 'You give' : `${left.name} gives`}</span>
          <span>{mine ? 'You get' : `${right.name} gives`}</span>
        </div>
        <ul className="trade-swaps__list">
          {trade.swaps.map((swap) => {
            const [gives, gets] = isPartner ? [swap.get, swap.give] : [swap.give, swap.get];
            return (
              <li key={swap.spot} className="trade-swap">
                <span className="trade-swap__spot">{swap.spotLabel}</span>
                <div className="trade-swap__side">
                  <span className="sr-only">{mine ? 'You give' : `${left.name} gives`}</span>
                  <StockLine leagueId={leagueId} stock={gives} />
                </div>
                <span className="trade-swap__arrow" aria-hidden="true">
                  ⇄
                </span>
                <div className="trade-swap__side">
                  <span className="sr-only">{mine ? 'You get' : `${right.name} gives`}</span>
                  <StockLine leagueId={leagueId} stock={gets} />
                </div>
              </li>
            );
          })}
        </ul>
      </div>

      {trade.message && (
        <p className="trade-card__message">
          <span className="sr-only">Message: </span>“{trade.message}”
        </p>
      )}
      {trade.reason && <p className="trade-card__reason">{trade.reason}</p>}

      <footer className="trade-card__foot">
        <p className="trade-card__when">
          {trade.status === 'PROPOSED' && <TimeLeft until={trade.expiresAt} label="Expires in" ended="Expired" />}
          {trade.status === 'ACCEPTED' && <TimeLeft until={trade.reviewEndsAt} label="Review ends in" ended="Review is over" />}
          {trade.status !== 'PROPOSED' && trade.status !== 'ACCEPTED' && (
            <time dateTime={trade.decidedAt ?? trade.createdAt}>{formatDateTime(trade.decidedAt ?? trade.createdAt)}</time>
          )}
          {trade.effectiveLabel && ['PROPOSED', 'ACCEPTED', 'EXECUTED'].includes(trade.status) && (
            <span>Counts from {trade.effectiveLabel}</span>
          )}
        </p>
        {actions && <div className="trade-card__actions">{actions}</div>}
      </footer>
    </article>
  );
}

export default TradeCard;
