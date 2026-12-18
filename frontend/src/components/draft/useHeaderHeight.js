import { useLayoutEffect, useState } from 'react';

// How tall the app's sticky header is now (it grows with the league tabs and the server banner), so the
// clock can stick right below it.
export default function useHeaderHeight() {
  const [height, setHeight] = useState(0);
  useLayoutEffect(() => {
    const header = document.querySelector('.app-header');
    if (!header) return undefined;
    const measure = () => setHeight(Math.round(header.getBoundingClientRect().height));
    measure();
    if (typeof ResizeObserver === 'undefined') return undefined;
    const observer = new ResizeObserver(measure);
    observer.observe(header);
    return () => observer.disconnect();
  }, []);
  return height;
}
