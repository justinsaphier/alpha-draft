import { useEffect, useState } from 'react';

// The time now, updated every `ms`, for countdowns and "5 min ago".
export default function useNow(ms = 30_000) {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), ms);
    return () => clearInterval(timer);
  }, [ms]);
  return now;
}
