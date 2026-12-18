import { useId, useState } from 'react';
import { formatPrice, formatTradeDate } from '../../utils/format.js';
import { changeOver, formatReturn } from '../../utils/stockMath.js';

const WIDTH = 320;

// A small price line without axes, for the stock card. points: [{ time: 'yyyy-mm-dd', value }].
// Drawn as plain SVG so a card in the draft room never waits for the chart library. Pointing at it
// reads out that day's close.
function Sparkline({ points, height = 64, label = 'Price' }) {
  const gradient = useId();
  const [hover, setHover] = useState(null);

  if (points.length < 2) {
    return <p className="sparkline-empty">The chart fills in as more closing prices are stored.</p>;
  }
  const values = points.map((point) => point.value);
  const low = Math.min(...values);
  const span = Math.max(...values) - low || 1;
  const x = (i) => (i / (points.length - 1)) * WIDTH;
  const y = (value) => 4 + (1 - (value - low) / span) * (height - 8);
  const line = points.map((point, i) => `${i === 0 ? 'M' : 'L'}${x(i).toFixed(1)} ${y(point.value).toFixed(1)}`).join('');
  const change = changeOver(points);
  const tone = change >= 0 ? 'up' : 'down';
  const at = hover != null && hover < points.length ? hover : null;
  const shown = points[at ?? points.length - 1];

  function track(event) {
    const box = event.currentTarget.getBoundingClientRect();
    if (box.width > 0) {
      const share = Math.min(1, Math.max(0, (event.clientX - box.left) / box.width));
      setHover(Math.round(share * (points.length - 1)));
    }
  }

  return (
    <figure className={`sparkline sparkline--${tone}`}>
      <figcaption className="sparkline__caption">
        <span>{at == null ? label : formatTradeDate(shown.time)}</span>
        <span className="mono">{at == null ? formatReturn(change) : formatPrice(shown.value)}</span>
      </figcaption>
      <div className="sparkline__plot" style={{ height }} onPointerMove={track} onPointerDown={track} onPointerLeave={() => setHover(null)}>
        <svg
          viewBox={`0 0 ${WIDTH} ${height}`}
          preserveAspectRatio="none"
          role="img"
          aria-label={`${label}: from ${formatPrice(points[0].value)} to ${formatPrice(values[values.length - 1])}, ${formatReturn(change)}`}
        >
          <defs>
            <linearGradient id={gradient} x1="0" y1="0" x2="0" y2="1">
              <stop offset="0" stopColor="currentColor" stopOpacity="0.22" />
              <stop offset="1" stopColor="currentColor" stopOpacity="0" />
            </linearGradient>
          </defs>
          <path d={`${line}L${WIDTH} ${height}L0 ${height}Z`} fill={`url(#${gradient})`} />
          <path d={line} fill="none" stroke="currentColor" strokeWidth="2" strokeLinejoin="round" vectorEffect="non-scaling-stroke" />
        </svg>
        {/* The dot is HTML: the stretched SVG would turn a circle into an oval. */}
        <span
          className="sparkline__dot"
          aria-hidden="true"
          style={{ left: `${(x(at ?? points.length - 1) / WIDTH) * 100}%`, top: `${(y(shown.value) / height) * 100}%` }}
        />
      </div>
    </figure>
  );
}

export default Sparkline;
