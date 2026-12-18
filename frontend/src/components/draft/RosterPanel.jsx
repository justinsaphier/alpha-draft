import { LivePrice } from '../../live/index.js';
import { formatPrice } from '../../utils/format.js';
import StockLink from './StockLink.jsx';

// Your six spots: what you have drafted, and when you fill the rest. picks are your own, in round order.
function RosterPanel({ picks, rounds, byTicker, leagueId, nextOverall, onOpen }) {
  const filled = picks.filter((p) => p.ticker).length;
  return (
    <>
      <div className="panel__head">
        <h2>My roster</h2>
        <span className="muted small">
          {filled} of {rounds.length} filled
        </span>
      </div>
      <ul className="dr-roster">
        {rounds.map((round) => {
          const pick = picks.find((p) => p.round === round.round);
          const stock = pick?.ticker ? byTicker.get(pick.ticker) : null;
          return (
            <li key={round.round} className={pick?.ticker ? 'is-filled' : undefined}>
              <div className="dr-roster__text">
                <span className="dr-roster__spot">{round.label}</span>
                {pick?.ticker ? (
                  <span className="dr-roster__stock">
                    <StockLink leagueId={leagueId} ticker={pick.ticker} onOpen={onOpen} className="mono strong" />{' '}
                    <span className="muted small">{stock?.name}</span>
                  </span>
                ) : (
                  <span className="muted small">
                    {pick ? `Empty · pick #${pick.overall}${pick.overall === nextOverall ? ', your next' : ''}` : 'Empty'}
                  </span>
                )}
              </div>
              {pick?.ticker && <LivePrice ticker={pick.ticker} placeholder={formatPrice(stock?.lastClose) || '—'} />}
            </li>
          );
        })}
      </ul>
    </>
  );
}

export default RosterPanel;
