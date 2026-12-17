import { useCallback, useEffect, useState } from 'react';

export const THEME_KEY = 'alpha-draft-theme';

// The saved theme ('dark' or 'light'); dark when nothing usable is saved.
export function savedTheme() {
  try {
    return window.localStorage.getItem(THEME_KEY) === 'light' ? 'light' : 'dark';
  } catch {
    return 'dark';
  }
}

// Puts the theme on <html data-theme>, where index.css reads it.
export function applyTheme(theme) {
  document.documentElement.dataset.theme = theme;
  // The phone browser's address bar takes the header colour of the theme.
  const meta = document.querySelector('meta[name="theme-color"]');
  const header = getComputedStyle(document.documentElement).getPropertyValue('--header-bg').trim();
  if (meta && header) meta.setAttribute('content', header);
}

// The current theme and a toggle that saves the choice for the next visit.
function useTheme() {
  const [theme, setTheme] = useState(savedTheme);

  useEffect(() => {
    applyTheme(theme);
    try {
      window.localStorage.setItem(THEME_KEY, theme);
    } catch {
      // Storage blocked (private mode): the theme still applies for this visit.
    }
  }, [theme]);

  const toggle = useCallback(() => setTheme((t) => (t === 'dark' ? 'light' : 'dark')), []);
  return { theme, toggle };
}

export default useTheme;
