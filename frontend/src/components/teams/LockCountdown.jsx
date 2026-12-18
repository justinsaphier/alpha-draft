import { useEffect, useState } from 'react';
import { formatDateTime } from '../../utils/format.js';
import { formatTimeLeft } from '../../utils/trades.js';

const DAY = new Intl.DateTimeFormat('en-US', { timeZone: 'America/New_York', month: 'short', day: 'numeric' });

// "Locks in 3d 4h · Jan 1". A month's calls lock when it starts in New York; the app closes the old
// month that evening, once the last closing prices are in, and calls can still change until then.
function LockCountdown({ locksAt, preseason = false }) {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 30_000);
    return () => clearInterval(timer);
  }, []);
  const left = new Date(locksAt).getTime() - now;
  if (left <= 0) {
    return (
      <span className="lock-countdown is-soon">
        {preseason ? 'Locks when the season is started' : 'Locks any moment, once last month’s closing prices are in'}
      </span>
    );
  }
  return (
    <time className={`lock-countdown ${left < 24 * 3600_000 ? 'is-soon' : ''}`} dateTime={locksAt} title={formatDateTime(locksAt)}>
      Locks in {formatTimeLeft(left)} · {DAY.format(new Date(locksAt))}
    </time>
  );
}

export default LockCountdown;
