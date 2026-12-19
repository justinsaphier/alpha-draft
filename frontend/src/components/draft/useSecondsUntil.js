import { useEffect, useState } from 'react';

// Whole seconds until a moment by the server's clock, never below 0; null without a moment. Checked four
// times a second so it never skips one, but re-renders only when the number changes.
export default function useSecondsUntil(moment, offset) {
  const [now, setNow] = useState(() => Date.now());
  const target = moment ? new Date(moment).getTime() : null;
  const left = target == null ? null : Math.max(0, Math.ceil((target - now - offset) / 1000));
  useEffect(() => {
    if (target == null) return undefined;
    let shown = null;
    const timer = setInterval(() => {
      const at = Date.now();
      const seconds = Math.max(0, Math.ceil((target - at - offset) / 1000));
      if (seconds !== shown) {
        shown = seconds;
        setNow(at);
      }
    }, 250);
    return () => clearInterval(timer);
  }, [target, offset]);
  return left;
}
