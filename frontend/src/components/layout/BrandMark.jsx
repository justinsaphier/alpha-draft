// The Alpha Draft logo: a solid square monogram with a geometric "A", beside a spaced wordmark.
function BrandMark({ compact = false }) {
  return (
    <div className="brand">
      <svg className="brand__mark" viewBox="0 0 24 24" width="26" height="26" aria-hidden="true">
        <rect className="brand__tile" width="24" height="24" rx="2" />
        <path className="brand__glyph" d="M6.25 19.25 12 5l5.75 14.25M8.75 14h6.5" />
      </svg>
      {!compact && (
        <span className="brand__name">
          <span className="brand__alpha">ALPHA</span>
          <span className="brand__draft">DRAFT</span>
        </span>
      )}
    </div>
  );
}

export default BrandMark;
