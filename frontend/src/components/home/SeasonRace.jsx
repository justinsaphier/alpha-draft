import { Suspense, lazy, useMemo } from 'react';
import ErrorBoundary from '../ui/ErrorBoundary.jsx';
import { Skeleton } from '../ui/Skeleton.jsx';

// The chart library is the heaviest part of the page, so it loads after the rest.
const SeasonChart = lazy(() => import('../charts/SeasonChart.jsx'));

// Every team's running total. Redrawn only when a number in the standings changes, not on every reload.
function SeasonRace({ standings, monthLabels, myTeamId }) {
  const key = JSON.stringify(standings);
  const steady = useMemo(() => JSON.parse(key), [key]);
  return (
    <section className="panel home-race" aria-labelledby="home-race-title">
      <div>
        <h2 id="home-race-title">Season race</h2>
        <p className="muted small">Running points total by team{myTeamId != null && '. Yours is the heavy line'}.</p>
      </div>
      <ErrorBoundary fallback={<p className="chart-empty">The chart could not be loaded. The standings have the same numbers.</p>}>
        <Suspense fallback={<Skeleton height={300} />}>
          <SeasonChart standings={steady} monthLabels={monthLabels} myTeamId={myTeamId} />
        </Suspense>
      </ErrorBoundary>
    </section>
  );
}

export default SeasonRace;
