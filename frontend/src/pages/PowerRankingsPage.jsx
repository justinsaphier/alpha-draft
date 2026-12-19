import { Link, useSearchParams } from 'react-router';
import InsightsProblem from '../components/insights/InsightsProblem.jsx';
import MonthTabs from '../components/insights/MonthTabs.jsx';
import { Move, Points, RichLine, TeamTag } from '../components/insights/pieces.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import useLoaded from '../hooks/useLoaded.js';
import { parseId, paths } from '../routes/paths.js';
import { useLeagueContext } from '../routes/useLeagueContext.js';
import { getPowerRankings } from '../services/insightsService.js';
import { allPlayText, monthLabel, rankingsWithMarket } from '../utils/recap.js';
import '../styles/insights.css';

// /leagues/:leagueId/power-rankings?month=2. Who is really the best team, after the latest scored
// month or the one in the address.
function PowerRankingsPage({ leagueId, token }) {
  const { league } = useLeagueContext();
  const [params] = useSearchParams();
  const asked = parseId(params.get('month'));
  const month = asked == null ? null : asked - 1;
  const { data, error, status, isLoading, reload } = useLoaded(
    `${leagueId}:${month ?? 'latest'}`,
    () => getPowerRankings(leagueId, month, token),
    `${leagueId}`,
  );

  if (status === 404) {
    return (
      <EmptyState
        as="h1"
        title="No rankings for that month"
        action={
          <Link className="button button--primary" to={paths.powerRankings(leagueId)}>
            See the latest rankings
          </Link>
        }
      >
        {error}
      </EmptyState>
    );
  }
  if (error) {
    return <InsightsProblem leagueId={leagueId} title="Could not load the power rankings" error={error} status={status} onRetry={reload} />;
  }
  if (!data) return <PageSkeleton label="Loading the power rankings…" />;
  if (data.month == null) {
    return (
      <EmptyState
        as="h1"
        title="No power rankings yet"
        action={
          <Link className="button button--primary" to={paths.leagueHome(leagueId)}>
            Back to the league
          </Link>
        }
      >
        They start once {monthLabel(league?.firstMonth)} is scored.
      </EmptyState>
    );
  }

  return (
    <div className="insights" aria-busy={isLoading}>
      <header className="recap-head">
        <div>
          <p className="eyebrow">After {data.label}</p>
          <h1>Power rankings</h1>
          <p className="muted">Who is really the best team: points, recent form and consistency.</p>
        </div>
        <div className="recap-head__actions">
          <Link className="button button--primary" to={paths.recap(leagueId, data.month + 1)}>
            {data.label} recap
          </Link>
          <Link className="button" to={paths.standings(leagueId)}>
            Standings
          </Link>
        </div>
      </header>

      {data.months.length > 1 && (
        <MonthTabs
          label="Rankings by month"
          value={data.month}
          items={data.months}
          to={(index) => `${paths.powerRankings(leagueId)}?month=${index + 1}`}
        />
      )}

      <ol className="power-list">
        {rankingsWithMarket(data).map(({ row, market }) =>
          market ? (
            <MarketRow key="market" market={market} />
          ) : (
            <PowerRow key={row.team.id} leagueId={leagueId} row={row} mine={row.team.id === data.myTeamId} />
          ),
        )}
      </ol>

      <details className="panel power-how">
        <summary>How it is worked out</summary>
        <p>
          Half the score is the season’s points, a quarter the latest month and a quarter the all-play record. Each part is
          the share of the league a team is ahead of, so 100 means first in everything and one huge month is not enough.
        </p>
        <p>
          <strong>All-play</strong> is a team’s record if it had played every other team every month: outscore five of seven
          and that month is 5-2.
        </p>
        {data.market && (
          <p>
            <strong>The market</strong> is the average S&amp;P 500 stock, held long in all six spots with a 2x on one. It is
            measured against the same teams but takes no place.
          </p>
        )}
      </details>
    </div>
  );
}

function PowerRow({ leagueId, row, mine }) {
  return (
    <li className={`power-row ${mine ? 'is-mine' : ''}`} style={{ '--team': row.team.color }}>
      <span className="power-row__rank">
        <span className="power-row__number">{row.rank}</span>
        <Move places={row.move} />
      </span>
      <div>
        <TeamTag leagueId={leagueId} team={row.team} mine={mine} />
        <p className="power-row__blurb">
          <RichLine leagueId={leagueId} line={row.blurb} />
        </p>
      </div>
      <Facts
        score={row.score}
        allPlay={row.allPlay}
        monthPoints={row.monthPoints}
        seasonPoints={row.seasonPoints}
        standing={row.standing}
      />
    </li>
  );
}

function MarketRow({ market }) {
  return (
    <li className="power-row power-row--market">
      <span className="power-row__rank" aria-hidden="true">
        –
      </span>
      <div>
        <span className="insight-name">The market</span>
        <p className="power-row__blurb">What holding the average stock would have done.</p>
      </div>
      <Facts score={market.score} allPlay={market.allPlay} monthPoints={market.monthPoints} seasonPoints={market.seasonPoints} />
    </li>
  );
}

function Facts({ score, allPlay, monthPoints, seasonPoints, standing }) {
  return (
    <div className="power-row__facts">
      <div className="power-score">
        <span className="power-score__bar" aria-hidden="true">
          <span style={{ width: `${score}%` }} />
        </span>
        <span className="mono">
          <span className="sr-only">Power score </span>
          {Math.round(score)}
        </span>
      </div>
      <dl>
        <div>
          <dt>All-play</dt>
          <dd className="mono">{allPlayText(allPlay)}</dd>
        </div>
        <div>
          <dt>Month</dt>
          <dd>
            <Points value={monthPoints} />
          </dd>
        </div>
        <div>
          <dt>Season</dt>
          <dd>
            <Points value={seasonPoints} />
          </dd>
        </div>
        {standing != null && (
          <div>
            <dt>Standings</dt>
            <dd className="mono">#{standing}</dd>
          </div>
        )}
      </dl>
    </div>
  );
}

export default PowerRankingsPage;
