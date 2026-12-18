// "+8.1%" for 8.1 (the trade endpoints send returns in percent), or a dash when there is none.
export function formatReturn(percent) {
  if (percent == null || !Number.isFinite(Number(percent))) return '—';
  const value = Number(percent);
  return `${value >= 0 ? '+' : ''}${value.toFixed(1)}%`;
}

export function returnTone(percent) {
  if (percent == null || Number(percent) === 0) return 'muted';
  return Number(percent) > 0 ? 'pos' : 'neg';
}

// "2d 4h", "3h 20m", "12m" or "under a minute".
export function formatTimeLeft(milliseconds) {
  const minutes = Math.floor(milliseconds / 60000);
  if (minutes < 1) return 'under a minute';
  const days = Math.floor(minutes / 1440);
  const hours = Math.floor((minutes % 1440) / 60);
  if (days > 0) return hours > 0 ? `${days}d ${hours}h` : `${days}d`;
  return hours > 0 ? `${hours}h ${minutes % 60}m` : `${minutes}m`;
}

// How a bot will weigh an offer: it says yes when what it receives has done at least as well over
// three months, on average, as what it gives up. Null when any return is missing.
export function botLeaning(swaps) {
  if (swaps.length === 0) return null;
  const average = (side) => {
    const returns = swaps.map((swap) => swap[side].return3m);
    return returns.some((value) => value == null) ? null : returns.reduce((sum, value) => sum + value, 0) / returns.length;
  };
  const offered = average('give');
  const asked = average('get');
  return offered == null || asked == null ? null : { offered, asked, likely: offered >= asked };
}

export const TRADE_STATUS_LABELS = {
  PROPOSED: 'Waiting for an answer',
  ACCEPTED: 'In review',
  EXECUTED: 'Completed',
  REJECTED: 'Turned down',
  CANCELLED: 'Cancelled',
  EXPIRED: 'Expired',
  VETOED: 'Vetoed',
};
