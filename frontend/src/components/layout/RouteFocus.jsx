import { useEffect, useRef } from 'react';
import { useLocation, useNavigationType } from 'react-router';
import { focusPageHeading } from './focusPageHeading.js';

// After every move to a new page: scroll to the top (back and forward keep the browser's own
// scrolling) and move focus to the new page's heading. Nothing happens on the first load.
function RouteFocus() {
  const { pathname } = useLocation();
  const navigationType = useNavigationType();
  const previous = useRef(pathname);

  useEffect(() => {
    if (previous.current === pathname) return undefined;
    previous.current = pathname;
    if (navigationType !== 'POP') {
      window.scrollTo(0, 0);
    }
    return focusPageHeading();
  }, [pathname, navigationType]);

  return null;
}

export default RouteFocus;
