import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { LivePrice } from '../../live/index.js';
import { paths } from '../../routes/paths.js';
import { formatDateTime, formatPrice } from '../../utils/format.js';
import { formatReturn, formatTimeLeft, returnTone } from '../../utils/trades.js';

// A percentage return with its sign, in green or red. The label says over how long.
export function Return({ value, label }) {
  return (
    <span className="trade-return">
      <span className="trade-return__label">{label}</span> <span className={`mono ${returnTone(value)}`}>{formatReturn(value)}</span>
    </span>
  );
}

// A stock in a trade or on a roster: ticker, company, live price and its 1-month return.
// link={false} inside a control, where a link would get in the way of the click.
export function StockLine({ leagueId, stock, link = true, note }) {
  return (
    <div className="trade-stock">
      <div className="trade-stock__head">
        {link ? (
          <Link className="ticker-link mono strong trade-stock__ticker" to={paths.stock(leagueId, stock.ticker)}>
            {stock.ticker}
          </Link>
        ) : (
          <span className="mono strong trade-stock__ticker">{stock.ticker}</span>
        )}
        <span className="trade-stock__name">{stock.name}</span>
      </div>
      <div className="trade-stock__numbers">
        <LivePrice ticker={stock.ticker} placeholder={formatPrice(stock.price) || '—'} />
        <Return value={stock.return1m} label="1M" />
      </div>
      {note && <p className="trade-stock__note">{note}</p>}
    </div>
  );
}

export function TeamName({ leagueId, team }) {
  return (
    <span className="trade-team">
      <span className="dot" style={{ background: team.color }} aria-hidden="true" />
      <Link className="text-link trade-team__name" to={paths.team(leagueId, team.id)}>
        {team.name}
      </Link>
      {team.bot && <span className="badge">Bot</span>}
    </span>
  );
}

// "Expires in 2d 4h", counting down, with the exact time on hover.
export function TimeLeft({ until, label, ended }) {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 30000);
    return () => clearInterval(timer);
  }, []);
  const left = new Date(until).getTime() - now;
  return (
    <time dateTime={until} title={formatDateTime(until)} className={left < 6 * 3600000 ? 'trade-time is-soon' : 'trade-time'}>
      {left > 0 ? `${label} ${formatTimeLeft(left)}` : ended}
    </time>
  );
}
