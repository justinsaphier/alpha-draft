import { useState } from 'react';
import { formatDateTime, formatPrice } from '../utils/format.js';
import { useLiveQuote } from './hooks.js';
import '../styles/live.css';

function signed(value, digits) {
  return `${value >= 0 ? '+' : ''}${value.toFixed(digits)}`;
}

function changeText(quote, showChange, showPercent) {
  const percent = `${signed(quote.changePct ?? 0, 2)}%`;
  if (showChange && showPercent) {
    return `${signed(quote.change, 2)} (${percent})`;
  }
  return showChange ? signed(quote.change, 2) : percent;
}

// Keyed by ticker, so a new ticker starts with its own "first update seen".
function Price({ ticker, showChange, showPercent, placeholder, className }) {
  const quote = useLiveQuote(ticker);
  // The update shown first: only later updates flash, so a page opening does not flash everything.
  const [firstSeq] = useState(quote?.seq);

  if (!quote) {
    return <span className={`live-price live-price--empty ${className}`.trim()}>{placeholder}</span>;
  }

  const flash = quote.seq !== firstSeq && quote.direction !== 0 ? (quote.direction > 0 ? 'up' : 'down') : null;
  const move = quote.change === null ? null : Math.sign(quote.change);
  const tone = move > 0 ? 'up' : move < 0 ? 'down' : 'flat';
  const title = `${quote.live ? 'Last trade' : 'Last close'}${quote.at === null ? '' : ` ${formatDateTime(quote.at)}`}`;

  return (
    <span className={`live-price ${className}`.trim()} title={title}>
      {/* A new key restarts the flash animation on every move. */}
      <span key={flash ? quote.seq : 'steady'} className={flash ? `live-price__value live-price__value--${flash}` : 'live-price__value'}>
        {formatPrice(quote.price)}
      </span>
      {(showChange || showPercent) && move !== null && (
        <span className={`live-price__change live-price__change--${tone}`}>
          <span aria-hidden="true">{move > 0 ? '▲' : move < 0 ? '▼' : '■'}</span>
          <span className="sr-only">{move > 0 ? 'up' : move < 0 ? 'down' : 'unchanged'}</span>
          {changeText(quote, showChange, showPercent)}
        </span>
      )}
    </span>
  );
}

// A ticker's live price, e.g. "$232.10 ▲ +1.60 (+0.69%)". The price flashes green or red for a
// moment when it moves (not with reduced motion); the arrow and the sign carry the same meaning
// without colour. Prices are deliberately not announced to screen readers on every tick.
// Needs a LiveQuotesProvider above it; shows the placeholder until there is a price.
export default function LivePrice({ ticker, showChange = false, showPercent = false, placeholder = '—', className = '' }) {
  return (
    <Price
      key={ticker}
      ticker={ticker}
      showChange={showChange}
      showPercent={showPercent}
      placeholder={placeholder}
      className={className}
    />
  );
}
