import { useEffect, useState } from 'react';
import { marketSession } from '../../utils/market.js';

const TIME = new Intl.DateTimeFormat('en-US', { timeZone: 'America/New_York', hour: 'numeric', minute: '2-digit' });

// "NYSE · Open · 2:14 PM ET": the US market session and the New York time, updated every 30s.
function MarketStatus() {
  const [now, setNow] = useState(() => new Date());

  useEffect(() => {
    const timer = setInterval(() => setNow(new Date()), 30_000);
    return () => clearInterval(timer);
  }, []);

  const session = marketSession(now);
  return (
    <span className={`market-status market-status--${session.phase}`} title="US equities, New York time">
      <span className="market-status__exchange">NYSE</span>
      <span className="market-status__dot" aria-hidden="true" />
      <span className="market-status__label">{session.label.replace('Market ', '')}</span>
      <span className="market-status__time">{TIME.format(now)} ET</span>
    </span>
  );
}

export default MarketStatus;
