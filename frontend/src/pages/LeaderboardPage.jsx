import { useEffect } from 'react';
import { Link } from 'react-router';
import StandingsTable from '../components/StandingsTable.jsx';
import SeasonRace from '../components/home/SeasonRace.jsx';
import PowerRankingsCard from '../components/insights/PowerRankingsCard.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import ErrorState from '../components/ui/ErrorState.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import useLeague from '../hooks/useLeague.js';
import usePolling from '../hooks/usePolling.js';
import useScoreboard from '../hooks/useScoreboard.js';
import { LiveBadge } from '../live/index.js';
import { paths } from '../routes/paths.js';
import '../styles/home.css';
import { remember, sawStandingsKey } from '../utils/remembered.js';

const REFRESH_MS = 60_000;

// The season's table: every team with its points month by month. The live month ticks with the prices;
// places and totals count finished months only.
function LeaderboardPage({ leagueId, token, onUnauthorized }) {
  const { summary, standings, error, refresh } = useLeague(leagueId, token, onUnauthorized);
  const { board } = useScoreboard(leagueId, token);
  usePolling(refresh, REFRESH_MS, { immediate: false });

  // Ticks off the last step of the getting-started list on the league home.
  useEffect(() => remember(sawStandingsKey(leagueId)), [leagueId]);

  if (!summary) {
    return error ? (
      <ErrorState as="h1" title="Could not load the standings" message={error} onRetry={refresh} />
    ) : (
      <PageSkeleton label="Loading the standings…" />
    );
  }

  const myTeamId = summary.myTeam?.id;
  const isLive = summary.status === 'IN_SEASON';
  const scored = isLive || summary.status === 'COMPLETE';
  if (!scored) {
    return (
      <EmptyState
        as="h1"
        title="No standings yet"
        action={
          <Link className="button button--primary" to={paths.leagueHome(leagueId)}>
            Go to the league
          </Link>
        }
      >
        The table starts with the first month of the season{summary.monthLabels[0] ? `, ${summary.monthLabels[0]}` : ''}.
      </EmptyState>
    );
  }

  const liveById = board?.live ? Object.fromEntries(board.teams.map((team) => [team.teamId, team.monthPoints])) : undefined;
  const teamHref = (teamId, month) => `${paths.team(leagueId, teamId)}${month == null ? '' : `?month=${month + 1}`}`;

  return (
    <div className="home">
      <header className="home-head">
        <div>
          <p className="eyebrow">{summary.name}</p>
          <h1>Standings</h1>
          <p className="muted">
            {summary.champion
              ? `${summary.champion} won the season.`
              : summary.finalizedMonths === 0
                ? 'The first month is being played. Places are set when it is scored.'
                : `After ${summary.finalizedMonths} of ${summary.seasonMonths} months.`}
          </p>
        </div>
        <div className="home-links">
          <Link className="button" to={paths.powerRankings(leagueId)}>
            Power rankings
          </Link>
          {summary.finalizedMonths > 0 && (
            <Link className="button" to={paths.recap(leagueId, summary.finalizedMonths)}>
              Latest recap
            </Link>
          )}
        </div>
      </header>

      <section className="panel" aria-labelledby="standings-title">
        <div className="panel__head">
          <div>
            <h2 id="standings-title">Season table</h2>
            <p className="muted small">Open a month’s points to see the calls behind them.</p>
          </div>
          {isLive && <LiveBadge />}
        </div>
        <StandingsTable
          standings={standings}
          monthLabels={summary.monthLabels}
          liveById={liveById}
          liveMonth={isLive ? summary.currentMonth : null}
          myTeamId={myTeamId}
          teamHref={teamHref}
          compareHref={myTeamId == null ? undefined : (teamId) => `${paths.compare(leagueId)}?a=${myTeamId}&b=${teamId}`}
        />
        <p className="muted small">
          {standings.some((row) => row.previousRank != null) && 'Arrows show the places each team moved with the last scored month. '}★ marks a
          team’s best month. Ties go to the better best month, then to the team that joined first.
        </p>
      </section>

      <PowerRankingsCard leagueId={leagueId} token={token} />

      <SeasonRace standings={standings} monthLabels={summary.monthLabels} myTeamId={myTeamId} />
    </div>
  );
}

export default LeaderboardPage;
