import { Suspense, lazy, useEffect, useMemo, useState } from 'react';
import { useLiveQuote } from '../../live/index.js';
import { getStockHistory } from '../../services/stockResearchService.js';
import { withLivePoint } from '../../utils/stockMath.js';
import ErrorState from '../ui/ErrorState.jsx';
import { Skeleton } from '../ui/Skeleton.jsx';

// The chart library is large, so it loads only when a stock page opens.
const PriceChart = lazy(() => import('./PriceChart.jsx'));

const RANGES = [
  ['1M', 'Past month'],
  ['3M', 'Past 3 months'],
  ['6M', 'Past 6 months'],
  ['1Y', 'Past year'],
  ['ALL', 'All stored prices'],
];
const HEIGHT = 320;

// The price chart with its range buttons. While the market is open, today's point follows the live
// price; it is never stored.
function PriceHistory({ ticker, token }) {
  const [range, setRange] = useState('3M');
  const [loaded, setLoaded] = useState({ key: null, closes: null, error: null });
  const [attempt, setAttempt] = useState(0);
  const quote = useLiveQuote(ticker);
  const key = `${ticker}|${range}`;

  useEffect(() => {
    const controller = new AbortController();
    getStockHistory(ticker, range, token, controller.signal).then(
      (history) => setLoaded({ key: `${ticker}|${range}`, closes: history.closes, error: null }),
      (err) => {
        if (!controller.signal.aborted) setLoaded({ key: `${ticker}|${range}`, closes: null, error: err.message });
      },
    );
    return () => controller.abort();
  }, [ticker, range, token, attempt]);

  // Another range keeps the old line up until the new one is there; another stock never does.
  const isThisStock = loaded.key?.startsWith(`${ticker}|`);
  const closes = isThisStock ? loaded.closes : null;
  const points = useMemo(() => withLivePoint(closes, quote), [closes, quote]);
  const shownRange = loaded.key?.split('|')[1];
  const label = RANGES.find(([value]) => value === shownRange)?.[1];

  return (
    <section className="panel" aria-labelledby="price-history-title" aria-busy={loaded.key !== key || undefined}>
      <div className="panel__head">
        <h2 id="price-history-title">Price</h2>
        <div className="range-buttons" role="group" aria-label="Chart range">
          {RANGES.map(([value, name]) => (
            <button key={value} type="button" aria-pressed={range === value} title={name} onClick={() => setRange(value)}>
              {value === 'ALL' ? 'All' : value}
            </button>
          ))}
        </div>
      </div>
      {isThisStock && loaded.error ? (
        <ErrorState
          title="Could not load the chart"
          message={loaded.error}
          onRetry={() => {
            setLoaded({ key: null, closes: null, error: null });
            setAttempt((n) => n + 1);
          }}
        />
      ) : !closes ? (
        <Skeleton height={HEIGHT} />
      ) : points.length < 2 ? (
        <p className="sparkline-empty">The chart fills in as more closing prices are stored.</p>
      ) : (
        <Suspense fallback={<Skeleton height={HEIGHT} />}>
          <PriceChart key={ticker} points={points} height={HEIGHT} rangeLabel={label} />
        </Suspense>
      )}
    </section>
  );
}

export default PriceHistory;
