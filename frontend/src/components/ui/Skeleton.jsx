import '../../styles/ui.css';

// A grey placeholder block that shimmers while content loads. Hidden from screen readers; wrap a
// group of them in something that says "Loading…" (PageSkeleton does).
export function Skeleton({ width = '100%', height = 14, radius, className = '' }) {
  return (
    <span
      className={`skeleton ${className}`}
      style={{ width, height, borderRadius: radius }}
      aria-hidden="true"
    />
  );
}

// A few lines of text, the last one shorter, like a paragraph.
export function SkeletonText({ lines = 3 }) {
  return (
    <span className="skeleton-text" aria-hidden="true">
      {Array.from({ length: lines }, (_, i) => (
        <Skeleton key={i} width={i === lines - 1 && lines > 1 ? '60%' : '100%'} />
      ))}
    </span>
  );
}

// A whole page loading: a title, a row of stat tiles and a panel. Used while a page's code or
// data loads, so the layout does not jump when the real page arrives.
export function PageSkeleton({ label = 'Loading…' }) {
  return (
    <div className="page-skeleton" role="status">
      <span className="sr-only">{label}</span>
      <Skeleton width="min(320px, 70%)" height={28} />
      <Skeleton width="min(480px, 90%)" height={14} />
      <div className="page-skeleton__tiles">
        <Skeleton height={68} />
        <Skeleton height={68} />
        <Skeleton height={68} />
      </div>
      <div className="page-skeleton__panel">
        <Skeleton width="30%" height={12} />
        <SkeletonText lines={4} />
      </div>
    </div>
  );
}
