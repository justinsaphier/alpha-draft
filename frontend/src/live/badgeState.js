import { marketSession } from '../utils/market.js';

const SESSION_OF_PHASE = { open: 'REGULAR', pre: 'PRE', after: 'POST', closed: 'CLOSED' };

// What LiveBadge shows for a live status ({ connected, source, session } from useLiveStatus).
// Before the server has said which session it is, the session comes from this computer's clock.
//   live       LIVE         prices are streaming during regular hours
//   simulated  SIMULATED    the dev profile's made-up prices (never in production)
//   delayed    DELAYED      regular hours, but no live source or the connection is down
//   pre        PRE-MARKET
//   post       AFTER HOURS
//   closed     CLOSED
// Null during regular hours when nothing on the page shows prices: the feed is off on purpose then,
// and calling that DELAYED would look like a fault.
export function badgeState(status, now = new Date()) {
  const session = status?.session ?? SESSION_OF_PHASE[marketSession(now).phase];
  const connected = Boolean(status?.connected);
  if (connected && status.source === 'simulated') {
    return { state: 'simulated', label: 'SIMULATED', title: 'Made-up prices for local development, not market data.' };
  }
  if (session === 'REGULAR') {
    if (!connected && status?.transport === 'off' && status.source !== 'none') {
      return null;
    }
    return connected
      ? { state: 'live', label: 'LIVE', title: 'Prices update every second.' }
      : {
          state: 'delayed',
          label: 'DELAYED',
          title: status?.source === 'none'
            ? 'Live prices are off. Prices are the last close.'
            : 'Reconnecting. Prices may be a little old.',
        };
  }
  if (session === 'PRE') {
    return { state: 'pre', label: 'PRE-MARKET', title: 'Before the 9:30 AM ET open. Prices are early trades or the last close.' };
  }
  if (session === 'POST') {
    return { state: 'post', label: 'AFTER HOURS', title: 'After the 4 PM ET close. Prices are late trades or the close.' };
  }
  return { state: 'closed', label: 'CLOSED', title: 'The market is closed. Prices are from the last trade or close.' };
}
