// Line icons for the navigation, drawn on a 20 x 20 grid in the text colour.
const PATHS = {
  home: 'M3 9.5 10 4l7 5.5V16.5a1 1 0 0 1-1 1h-3.5v-5h-5v5H4a1 1 0 0 1-1-1z',
  // Long and short: one arrow up, one down.
  calls: 'M6.5 16V4.5M3.5 7.5l3-3 3 3M13.5 4v11.5M10.5 12.5l3 3 3-3',
  standings: 'M2.5 17h15M3.5 17v-5h4v5M8 17V7h4v10M12.5 17v-7.5h4V17',
  draft: 'M3.5 3.5h13v13h-13zM3.5 8h13M3.5 12.5h13M8 3.5v13M12.5 3.5v13',
  leagues: 'M10 2.75 16 5.25v4.5c0 3.7-2.45 6.4-6 7.5-3.55-1.1-6-3.8-6-7.5v-4.5z',
  stocks: 'M3 14.5 7.25 9.5l3 3L16.5 5.5M12.5 5.5h4v4M3 17.5h14',
  trophy: 'M6.25 3.5h7.5v3.75a3.75 3.75 0 0 1-7.5 0zM6.25 5H3.75v.75A2.75 2.75 0 0 0 6.5 8.5M13.75 5h2.5v.75A2.75 2.75 0 0 1 13.5 8.5M10 11v3.25M7 16.75h6',
  user: 'M10 10a3.25 3.25 0 1 0 0-6.5 3.25 3.25 0 0 0 0 6.5zM3.75 17.25a6.25 6.25 0 0 1 12.5 0',
  // Two arrows passing each other.
  trades: 'M3.5 7h12M12.5 4l3 3-3 3M16.5 13h-12M7.5 10l-3 3 3 3',
  compare: 'M7 3.5v13M13 3.5v13M3.5 7h3.5M13 13h3.5M3.5 13h3.5M13 7h3.5',
  settings: 'M10 12.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5zM10 2.5v2M10 15.5v2M2.5 10h2M15.5 10h2M4.7 4.7l1.4 1.4M13.9 13.9l1.4 1.4M4.7 15.3l1.4-1.4M13.9 6.1l1.4-1.4',
  plus: 'M10 4v12M4 10h12',
  bell: 'M5 14V9a5 5 0 0 1 10 0v5l1.5 1.5h-13zM8.25 17.5a1.9 1.9 0 0 0 3.5 0',
  admin: 'M10 2.75 16 5.25v4.5c0 3.7-2.45 6.4-6 7.5-3.55-1.1-6-3.8-6-7.5v-4.5zM7.5 10l1.75 1.75L12.75 8.25',
  theme: 'M10 3a7 7 0 1 0 0 14 7 7 0 0 0 0-14zM10 3v14',
  signOut: 'M8 3.5H4.5v13H8M12 6.5 15.5 10 12 13.5M15.5 10H7.5',
  chevronDown: 'M5.5 8 10 12.5 14.5 8',
  check: 'M4.5 10.5 8.25 14.25 15.5 6.5',
  close: 'M5.5 5.5l9 9M14.5 5.5l-9 9',
};

function Icon({ name, size = 20, className = '' }) {
  if (name === 'more') {
    return (
      <svg className={`icon ${className}`} viewBox="0 0 20 20" width={size} height={size} aria-hidden="true">
        <circle cx="4.5" cy="10" r="1.5" fill="currentColor" />
        <circle cx="10" cy="10" r="1.5" fill="currentColor" />
        <circle cx="15.5" cy="10" r="1.5" fill="currentColor" />
      </svg>
    );
  }
  return (
    <svg
      className={`icon ${className}`}
      viewBox="0 0 20 20"
      width={size}
      height={size}
      fill="none"
      stroke="currentColor"
      strokeWidth="1.6"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d={PATHS[name]} />
    </svg>
  );
}

export default Icon;
