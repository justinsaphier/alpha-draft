import { Link } from 'react-router';
import ActionStack from '../components/home/ActionStack.jsx';
import ActivityFeed from '../components/home/ActivityFeed.jsx';
import HomeHero from '../components/home/HomeHero.jsx';
import LeagueChat from '../components/home/LeagueChat.jsx';
import LeagueLobby from '../components/home/LeagueLobby.jsx';
import OnboardingChecklist from '../components/home/OnboardingChecklist.jsx';
import RecapCard from '../components/home/RecapCard.jsx';
import RosterPanel from '../components/home/RosterPanel.jsx';
import Scoreboard from '../components/home/Scoreboard.jsx';
import SeasonRace from '../components/home/SeasonRace.jsx';
import StandingsSnapshot from '../components/home/StandingsSnapshot.jsx';
import TeamsPanel from '../components/home/TeamsPanel.jsx';
import ErrorState from '../components/ui/ErrorState.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import useLeague from '../hooks/useLeague.js';
import useLeagueOverview from '../hooks/useLeagueOverview.js';
import useNow from '../hooks/useNow.js';
import usePendingTrades from '../hooks/usePendingTrades.js';
import usePolling from '../hooks/usePolling.js';
import useScoreboard from '../hooks/useScoreboard.js';
import { paths } from '../routes/paths.js';
import '../styles/home.css';
import { actionItems, checklistSteps } from '../utils/homeActions.js';
import { recall, sawStandingsKey } from '../utils/remembered.js';

const REFRESH_MS = 60_000;
// Picks go by quickly, so the draft is checked more often.
const DRAFT_REFRESH_MS = 10_000;

// The league home: how you are doing, what is waiting for you, and what is happening in the league. The
// points and the order of the scoreboard follow the live prices.
function DashboardPage({ leagueId, token, onUnauthorized }) {
  const { summary, standings, error, refresh } = useLeague(leagueId, token, onUnauthorized);
  const refreshMs = summary?.status === 'DRAFTING' ? DRAFT_REFRESH_MS : REFRESH_MS;
  const { board } = useScoreboard(leagueId, token);
  const overview = useLeagueOverview(leagueId, token, refreshMs);
  const pendingTrades = usePendingTrades(leagueId);
  const now = useNow();
  usePolling(refresh, refreshMs, { immediate: false });

  if (!summary) {
    return error ? (
      <ErrorState as="h1" title="Could not load the league" message={error} onRetry={refresh} />
    ) : (
      <PageSkeleton label="Loading your league…" />
    );
  }

  const myTeamId = summary.myTeam?.id;
  const row = standings.find((line) => line.teamId === myTeamId);
  const score = board?.teams.find((team) => team.teamId === myTeamId);
  const scored = summary.status === 'IN_SEASON' || summary.status === 'COMPLETE';
  const isMember = Boolean(summary.myTeam) || summary.canManage;
  const open = summary.status === 'REGISTRATION';
  const items = actionItems({ summary, overview, pendingTrades, locksAt: board?.locksAt, now });
  const steps = checklistSteps({ summary, overview, sawStandings: recall(sawStandingsKey(leagueId)) !== null });

  return (
    <div className="home">
      <HomeHero summary={summary} row={row} score={score} board={board} />
      <ActionStack items={items} />
      {scored && <RecapCard key={summary.finalizedMonths} summary={summary} row={row} />}
      {!summary.myTeam && !open && (
        <p className="notice">
          You are looking in from outside: this league has already drafted.{' '}
          <Link to={paths.leagues()}>Find one with open seats</Link> or <Link to={paths.newLeague()}>start your own</Link>.
        </p>
      )}
      <OnboardingChecklist leagueId={leagueId} steps={steps} />
      {open && <LeagueLobby summary={summary} token={token} onJoined={refresh} />}

      <div className="home-columns">
        <div className="home-columns__main">
          {board?.live && <Scoreboard board={board} myTeamId={myTeamId} />}
          {summary.myTeam && <RosterPanel summary={summary} board={board} score={score} />}
          {scored && standings.length > 0 && (
            <SeasonRace standings={standings} monthLabels={summary.monthLabels} myTeamId={myTeamId} />
          )}
          {!scored && isMember && <LeagueChat leagueId={leagueId} token={token} />}
        </div>
        <div className="home-columns__side">
          {scored && standings.length > 0 && (
            <StandingsSnapshot
              leagueId={leagueId}
              standings={standings}
              myTeamId={myTeamId}
              finished={summary.status === 'COMPLETE'}
            />
          )}
          {!scored && !open && <TeamsPanel summary={summary} board={board} />}
          {isMember && <ActivityFeed leagueId={leagueId} token={token} />}
          {scored && isMember && <LeagueChat leagueId={leagueId} token={token} />}
        </div>
      </div>
    </div>
  );
}

export default DashboardPage;
