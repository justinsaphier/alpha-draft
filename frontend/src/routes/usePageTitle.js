import { useEffect } from 'react';

export const APP_NAME = 'Alpha Draft';

// "Draft room · Tulane Trading Club · Alpha Draft". Empty parts are skipped.
export function pageTitle(...parts) {
  return [...parts.filter(Boolean), APP_NAME].join(' · ');
}

// Sets the browser tab title while the calling page is on screen.
export function usePageTitle(...parts) {
  const title = pageTitle(...parts);
  useEffect(() => {
    document.title = title;
  }, [title]);
}
