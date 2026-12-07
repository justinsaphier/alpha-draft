import { TrendingDown, TrendingUp } from 'lucide-react';
import { formatPrice } from '../../utils/format.js';

// A scrolling strip of your holdings with this month's return, like the tape on a market site.
// items: [{ ticker, price, returnPct }] where returnPct is a percentage (2.5 means +2.5%).
// The list is drawn twice so the CSS animation can loop without a gap; the copy is hidden from
// screen readers.
function TickerTape({ items, label = 'Your holdings, month to date' }) {
  const rows = (items ?? []).filter((item) => item && item.ticker);
  if (rows.length === 0) {
    return null;
  }
  const strip = (hidden) => (
    <ul className="ticker-tape__strip" aria-hidden={hidden || undefined}>
      {rows.map((item) => {
        const hasReturn = item.returnPct != null && Number.isFinite(Number(item.returnPct));
        const up = hasReturn && Number(item.returnPct) >= 0;
        return (
          <li key={item.ticker} className="ticker-tape__item">
            <span className="ticker-tape__symbol">{item.ticker}</span>
            <span className="ticker-tape__price">{formatPrice(item.price) || '—'}</span>
            {hasReturn && (
              <span className={`ticker-tape__change ${up ? 'pos' : 'neg'}`}>
                {up ? <TrendingUp size={13} aria-hidden="true" /> : <TrendingDown size={13} aria-hidden="true" />}
                {`${up ? '+' : ''}${Number(item.returnPct).toFixed(2)}%`}
              </span>
            )}
          </li>
        );
      })}
    </ul>
  );
  return (
    <div className="ticker-tape" role="region" aria-label={label}>
      <span className="ticker-tape__label">MTD</span>
      <div className="ticker-tape__viewport">
        <div className="ticker-tape__track" style={{ animationDuration: `${Math.max(rows.length * 5, 20)}s` }}>
          {strip(false)}
          {strip(true)}
        </div>
      </div>
    </div>
  );
}

export default TickerTape;
