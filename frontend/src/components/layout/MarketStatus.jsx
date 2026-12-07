import { useEffect, useState } from 'react';
import { marketSession } from '../../utils/market.js';

// A small "Market open / closed" chip with a pulsing dot while the US market trades.
function MarketStatus() {
  const [session, setSession] = useState(() => marketSession());

  useEffect(() => {
    const timer = setInterval(() => setSession(marketSession()), 30_000);
    return () => clearInterval(timer);
  }, []);

  return (
    <span className={`market-status market-status--${session.phase}`} title="US equities, New York time">
      <span className="market-status__dot" aria-hidden="true" />
      {session.label}
    </span>
  );
}

export default MarketStatus;
