import { fmtPts } from '../../utils/points.js';

// The shared hover card for every chart: a title and one row per series, best first.
function ChartTooltip({ active, payload, label, title }) {
  if (!active || !payload || payload.length === 0) {
    return null;
  }
  const rows = [...payload].sort((a, b) => Number(b.value) - Number(a.value));
  return (
    <div className="chart-tooltip">
      <p className="chart-tooltip__title">{title ?? label}</p>
      <ul>
        {rows.map((row) => (
          <li key={row.dataKey ?? row.name}>
            <span className="dot" style={{ background: row.color ?? row.payload?.color }} aria-hidden="true" />
            <span className="chart-tooltip__name">{row.name}</span>
            <span className={`chart-tooltip__value ${Number(row.value) >= 0 ? 'pos' : 'neg'}`}>{fmtPts(row.value)}</span>
          </li>
        ))}
      </ul>
    </div>
  );
}

export default ChartTooltip;
