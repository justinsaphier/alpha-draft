// The Alpha Draft logo: a rising line in a rounded tile, with the wordmark beside it.
function BrandMark({ compact = false }) {
  return (
    <div className="brand">
      <svg className="brand__mark" viewBox="0 0 32 32" width="32" height="32" aria-hidden="true">
        <defs>
          <linearGradient id="brand-tile" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0" stopColor="#3b82f6" />
            <stop offset="1" stopColor="#16c784" />
          </linearGradient>
        </defs>
        <rect width="32" height="32" rx="8" fill="url(#brand-tile)" />
        <path d="M7 21.5l5.5-5.5 4 3.5L25 11" fill="none" stroke="#fff" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" />
        <path d="M20 11h5v5" fill="none" stroke="#fff" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" />
      </svg>
      {!compact && (
        <span className="brand__name">
          Alpha<span className="brand__accent">Draft</span>
        </span>
      )}
    </div>
  );
}

export default BrandMark;
