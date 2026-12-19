import { Link, useParams } from 'react-router';
import AddToCalendarButton from '../components/insights/AddToCalendarButton.jsx';
import InsightsProblem from '../components/insights/InsightsProblem.jsx';
import MonthTabs from '../components/insights/MonthTabs.jsx';
import { Awards, CallList, DraftWatch, Finish, Matchup, MyMonth } from '../components/insights/RecapSections.jsx';
import ShareRecapButton from '../components/insights/ShareRecapButton.jsx';
import { RichLine } from '../components/insights/pieces.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import useLoaded from '../hooks/useLoaded.js';
import { parseId, paths } from '../routes/paths.js';
import { useLeagueContext } from '../routes/useLeagueContext.js';
import { getRecap, getRecaps } from '../services/insightsService.js';
import { monthLabel, recapText } from '../utils/recap.js';
import '../styles/insights.css';

// Told by the sections below the story, so the story does not say them twice.
const TOLD_BELOW = ['BEST_CALL', 'WORST_CALL', 'SWEEP', 'CLIMBER', 'REGRET'];
const DAY = new Intl.DateTimeFormat('en-US', { month: 'long', day: 'numeric' });

// /leagues/:leagueId/recap[/:month]. One scored month's story; without a month, the latest one.
function RecapPage({ leagueId, token }) {
  const { month: rawMonth } = useParams();
  const { league } = useLeagueContext();
  const issues = useLoaded(`${leagueId}`, () => getRecaps(leagueId, token));
  const month = rawMonth == null ? (issues.data?.[0]?.month ?? null) : (parseId(rawMonth) ?? 0) - 1;
  const known = issues.data?.some((issue) => issue.month === month) ?? false;
  const recap = useLoaded(known ? `${leagueId}:${month}` : null, () => getRecap(leagueId, month, token), `${leagueId}`);

  const failed = issues.error ? issues : recap.error ? recap : null;
  if (failed) {
    return (
      <InsightsProblem
        leagueId={leagueId}
        title="Could not load the recap"
        error={failed.error}
        status={failed.status}
        onRetry={failed.reload}
      />
    );
  }
  if (!issues.data) return <PageSkeleton label="Loading the recap…" />;
  if (issues.data.length === 0) return <NoRecapYet leagueId={leagueId} league={league} />;
  if (!known) {
    return (
      <EmptyState
        as="h1"
        title="No recap for that month"
        action={
          <Link className="button button--primary" to={paths.recap(leagueId)}>
            Read the latest recap
          </Link>
        }
      >
        A month gets its recap the evening it is scored.
      </EmptyState>
    );
  }
  if (!recap.data) return <PageSkeleton label="Loading the recap…" />;
  return <Issue leagueId={leagueId} league={league} issues={issues.data} recap={recap.data} month={month} isLoading={recap.isLoading} />;
}

function NoRecapYet({ leagueId, league }) {
  const playing = league?.status === 'IN_SEASON' || league?.status === 'PRESEASON';
  return (
    <EmptyState
      as="h1"
      title="No recap yet"
      action={
        <>
          <Link className="button button--primary" to={playing ? paths.calls(leagueId) : paths.draft(leagueId)}>
            {playing ? 'Set your calls' : 'Go to the draft room'}
          </Link>
          <AddToCalendarButton league={league} events={['scored']} label="Add scoring days to calendar" />
        </>
      }
    >
      The first one arrives when {monthLabel(league?.firstMonth)} is scored: who won the month, the best and worst calls,
      and whether anyone beat the market.
    </EmptyState>
  );
}

function Issue({ leagueId, league, issues, recap, month, isLoading }) {
  const teams = Object.fromEntries(recap.teams.map((team) => [team.id, team]));
  const [lead, ...others] = recap.headlines;
  const story = others.filter((headline) => !TOLD_BELOW.includes(headline.kind));
  const mine = recap.table.find((row) => row.teamId === recap.myTeamId);
  const leagueName = league?.name ?? 'Our league';
  const monthsLeft = recap.seasonMonths - 1 - issues[0].month;

  return (
    <div className="insights" aria-busy={isLoading}>
      <header className="recap-head">
        <div>
          <p className="eyebrow">The Alpha Draft Monthly</p>
          <h1>{recap.label} recap</h1>
          <p className="muted">
            Month {recap.month + 1} of {recap.seasonMonths}
            {recap.scoredAt && `, scored ${DAY.format(new Date(recap.scoredAt))}`}
          </p>
        </div>
        <div className="recap-head__actions">
          <ShareRecapButton
            title={`${leagueName}: ${recap.label} recap`}
            text={recapText(recap, leagueName, window.location.origin, leagueId)}
          />
          <AddToCalendarButton league={league} team={mine && teams[mine.teamId]} events={['calls', 'scored']} />
        </div>
      </header>

      {issues.length > 1 && (
        <MonthTabs
          label="Recaps by month"
          value={month}
          to={(index) => paths.recap(leagueId, index + 1)}
          items={[...issues].reverse().map((issue) => ({
            month: issue.month,
            label: issue.label,
            note: issue.winners.length === 1 ? issue.winners[0].name : `${issue.winners.length} winners`,
          }))}
        />
      )}

      <div className="recap-top">
        <section className="panel recap-story">
          <h2 className="sr-only">Headlines</h2>
          <p className="recap-story__lead">
            <RichLine leagueId={leagueId} line={lead.line} />
          </p>
          <ul className="recap-story__more">
            {story.map((headline) => (
              <li key={headline.kind}>
                <RichLine leagueId={leagueId} line={headline.line} />
              </li>
            ))}
          </ul>
        </section>
        {mine && <MyMonth leagueId={leagueId} recap={recap} row={mine} />}
      </div>

      <Awards leagueId={leagueId} awards={recap.awards} teams={teams} />

      <div className="recap-pair">
        <CallList leagueId={leagueId} teams={teams} title="Best calls" calls={recap.best} empty="Nobody made points this month." />
        <CallList leagueId={leagueId} teams={teams} title="Worst calls" calls={recap.worst} empty="Nobody lost points this month." />
      </div>

      <Finish leagueId={leagueId} recap={recap} teams={teams} />

      <div className="recap-pair">
        <Matchup leagueId={leagueId} matchup={recap.matchup} teams={teams} />
        <DraftWatch leagueId={leagueId} draft={recap.draft} teams={teams} label={recap.label} />
      </div>

      <section className="panel recap-foot">
        <p>
          {monthsLeft > 0
            ? `${monthsLeft === 1 ? 'One month' : `${monthsLeft} months`} still to play. The next recap arrives when the live month is scored.`
            : 'That was the season.'}
        </p>
        <div className="recap-foot__links">
          <Link className="button" to={paths.powerRankings(leagueId)}>
            Power rankings
          </Link>
          <Link className="button" to={paths.standings(leagueId)}>
            Standings
          </Link>
        </div>
      </section>
    </div>
  );
}

export default RecapPage;
