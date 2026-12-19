import { badgeState } from './badgeState.js';
import { useLiveStatus } from './hooks.js';
import '../styles/live.css';

// "● LIVE" (the dot pulses) while prices stream during market hours; otherwise PRE-MARKET,
// AFTER HOURS, CLOSED or DELAYED, with the reason in the tooltip. The words carry the meaning,
// not the colour, and nothing is announced when it changes.
export default function LiveBadge({ className = '' }) {
  const badge = badgeState(useLiveStatus());
  if (!badge) {
    return null;
  }
  return (
    <span className={`live-badge live-badge--${badge.state} ${className}`.trim()} title={badge.title}>
      <span className="live-badge__dot" aria-hidden="true" />
      <span className="live-badge__label">{badge.label}</span>
    </span>
  );
}
