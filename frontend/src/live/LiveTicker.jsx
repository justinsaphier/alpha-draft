import LivePrice from './LivePrice.jsx';
import '../styles/live.css';

// A compact chip: the ticker, its live price and today's change in percent.
export default function LiveTicker({ ticker, className = '' }) {
  return (
    <span className={`live-ticker ${className}`.trim()}>
      <span className="live-ticker__symbol">{ticker}</span>
      <LivePrice ticker={ticker} showPercent />
    </span>
  );
}
