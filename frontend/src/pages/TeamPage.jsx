import { lazy, Suspense, useMemo } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import DivergingBar from '../components/charts/DivergingBar.jsx';
import CallResults from '../components/teams/CallResults.jsx';
import MonthStrip from '../components/teams/MonthStrip.jsx';
import RosterTable from '../components/teams/RosterTable.jsx';
import WhatIfCard from '../components/teams/WhatIfCard.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import ErrorState from '../components/ui/ErrorState.jsx';
import { PageSkeleton, Skeleton, SkeletonText } from '../components/ui/Skeleton.jsx';
import useLeague from '../hooks/useLeague.js';
import useTeamDetail from '../hooks/useTeamDetail.js';
import useTeamSheet from '../hooks/useTeamSheet.js';
import { LiveBadge } from '../live/index.js';
import { parseId, paths } from '../routes/paths.js';
import { monthFromParam, monthItems, pointsTone } from '../utils/calls.js';
import { fmtPts } from '../utils/points.js';
import '../styles/teams.css';

// The chart library is big, so it loads after the rest of the page.
const SeasonChart = lazy(() => import('../components/charts/SeasonChart.jsx'));

// /leagues/:leagueId/teams/:teamId?month=3. One team: who runs it, how it is doing, its roster and
// calls month by month, and what better calls would have scored.
function TeamPage({ leagueId, token, onUnauthorized }) {
  const { teamId: rawTeamId } = useParams();
  const teamId = parseId(rawTeamId);
  const { summary, standings, error, refresh } = useLeague(leagueId, token, onUnauthorized);
  const [params, setParams] = useSearchParams();
  const month = summary ? monthFromParam(params.get('month'), summary.monthLabels.length) : null;
  const detail = useTeamDetail(leagueId, teamId, month, token);
  const { team } = detail;

  if (teamId == null || detail.status === 404) {
    return (
      <EmptyState
        as="h1"
        title="Team not found"
        action={
          <Link className="button" to={paths.standings(leagueId)}>
            Back to the standings
          </Link>
        }
      >
        This league has no team at this address.
      </EmptyState>
    );
  }
  if ((error && !summary) || (detail.error && !team)) {
    return (
      <ErrorState
        as="h1"
        title="Could not load the team"
        message={error ?? detail.error}
        onRetry={() => {
          refresh();
          detail.reload();
        }}
      />
    );
  }
  if (!summary || !team) {
    return <PageSkeleton label="Loading the team…" />;
  }
  const chooseMonth = (index) =>
    setParams(
      (current) => {
        const next = new URLSearchParams(current);
        next.set('month', String(index + 1));
        return next;
      },
      { replace: true },
    );
  return (
    <Team
      key={teamId}
      leagueId={leagueId}
      token={token}
      summary={summary}
      standings={standings}
      team={team}
      month={month ?? Math.min(Math.max(summary.currentMonth, 0), summary.monthLabels.length - 1)}
      onMonth={chooseMonth}
      detailError={detail.error}
      onRetry={detail.reload}
    />
  );
}

function Team({ leagueId, token, summary, standings, team, month, onMonth, detailError, onRetry }) {
  const inSeason = team.leagueStatus === 'IN_SEASON';
  const started = inSeason || team.leagueStatus === 'COMPLETE';
  const liveMonth = inSeason ? team.currentMonth : null;
  // The live month feeds the points in the header whichever month is open below.
  const live = useTeamSheet(leagueId, team.id, liveMonth, token);
  const locked = started && Boolean(team.months[month]?.live || team.months[month]?.finished);
  const other = useTeamSheet(leagueId, team.id, locked && month !== liveMonth ? month : null, token);
  const open = month === liveMonth ? live : other;

  const row = standings.find((r) => r.teamId === team.id);
  const livePoints = live.sheet ? live.total : team.livePoints;
  const canMove = inSeason || team.leagueStatus === 'PRESEASON';
  const monthLabel = summary.monthLabels[month];
  const roster =
    team.rosterMonth === month ? (
      <RosterTable leagueId={leagueId} label={monthLabel} roster={team.roster} />
    ) : detailError ? (
      <ErrorState title="Could not load this roster" message={detailError} onRetry={onRetry} />
    ) : (
      <SkeletonText lines={6} />
    );

  return (
    <div className="team-page">
      <TeamHeader leagueId={leagueId} summary={summary} team={team} livePoints={livePoints} started={started} canMove={canMove} />

      {team.roster.length === 0 ? (
        <EmptyState
          title="No stocks yet"
          action={
            <Link className="button button--primary" to={paths.draft(leagueId)}>
              Go to the draft room
            </Link>
          }
        >
          Each team drafts six stocks, one from each group of sectors.
        </EmptyState>
      ) : (
        <>
          {canMove && team.moves.length > 0 && <Moves leagueId={leagueId} team={team} />}

          <MonthStrip items={monthItems(summary, row)} value={month} onChange={onMonth} />

          {locked ? (
            <section className="panel">
              <div className="panel__head">
                <div>
                  <h2>{monthLabel} calls</h2>
                  {open.sheet?.carriedOver && (
                    <p className="muted small">
                      No calls were submitted, so {month > 0 ? 'the month before’s carried over' : 'every stock went long'}.
                    </p>
                  )}
                </div>
                {month === liveMonth && <LiveBadge />}
              </div>
              {open.error ? (
                <p className="notice notice--error" role="alert">
                  {open.error}
                </p>
              ) : open.sheet ? (
                <CallResults leagueId={leagueId} sheet={open.sheet} rows={open.rows} total={open.total} />
              ) : (
                <div role="status">
                  <span className="sr-only">Loading the calls…</span>
                  <SkeletonText lines={6} />
                </div>
              )}
            </section>
          ) : (
            <section className="panel">
              <div className="panel__head">
                <h2>{monthLabel} roster</h2>
                <LiveBadge />
              </div>
              <p className="muted small">
                {team.mine ? (
                  <>
                    Only you can see your {monthLabel} calls until they lock.{' '}
                    <Link className="text-link" to={`${paths.calls(leagueId)}?month=${month + 1}`}>
                      Open them
                    </Link>
                  </>
                ) : (
                  `${team.name}’s calls for ${monthLabel} stay hidden until the month starts.`
                )}
              </p>
              {roster}
            </section>
          )}

          {team.months[month]?.finished && (
            <WhatIfCard key={month} leagueId={leagueId} teamId={team.id} month={month} token={token} mine={team.mine} />
          )}

          {locked && (
            <section className="panel">
              <h2>{monthLabel} roster</h2>
              {roster}
            </section>
          )}

          {started && row && (
            <Season leagueId={leagueId} summary={summary} standings={standings} team={team} row={row} livePoints={livePoints} />
          )}
        </>
      )}
    </div>
  );
}

function TeamHeader({ leagueId, summary, team, livePoints, started, canMove }) {
  const myTeamId = summary.myTeam?.id ?? null;
  return (
    <header className="team-head" style={{ '--team': team.color }}>
      <div className="team-head__who">
        <p className="eyebrow">{team.mine ? 'Your team' : summary.name}</p>
        <h1>{team.name}</h1>
        <p className="muted">
          {team.bot && 'A bot fills this seat.'}
          {team.owner && (
            <>
              Run by{' '}
              <Link className="text-link" to={paths.user(team.owner.userId)}>
                {team.owner.name}
              </Link>
            </>
          )}
        </p>
        <div className="team-head__actions">
          {team.mine ? (
            <>
              {canMove && (
                <Link className="button button--primary" to={paths.calls(leagueId)}>
                  Set calls
                </Link>
              )}
              {canMove && (
                <Link className="button" to={paths.moves(leagueId)}>
                  Add / drop
                </Link>
              )}
              <Link className="button" to={paths.leagueSettings(leagueId)}>
                Edit team
              </Link>
            </>
          ) : (
            myTeamId != null && (
              <>
                {canMove && (
                  <Link className="button button--primary" to={paths.proposeTrade(leagueId, team.id)}>
                    Propose trade
                  </Link>
                )}
                <Link className="button" to={`${paths.compare(leagueId)}?a=${myTeamId}&b=${team.id}`}>
                  Compare with my team
                </Link>
              </>
            )
          )}
        </div>
      </div>
      {started && (
        <dl className="team-head__stats">
          <Stat label="Rank" value={`#${team.rank}`} hint={`of ${team.teamCount}`} />
          <Stat label="Season" value={fmtPts(team.seasonPoints)} tone={pointsTone(team.seasonPoints)} />
          {livePoints != null && (
            <Stat label={`${summary.monthLabels[team.currentMonth]} so far`} value={fmtPts(livePoints)} tone={pointsTone(livePoints)} />
          )}
        </dl>
      )}
    </header>
  );
}

// The running total against one other team (mine, or the best of the rest) and each month's points.
function Season({ leagueId, summary, standings, team, row, livePoints }) {
  const myTeamId = summary.myTeam?.id ?? null;
  const others = standings.filter((r) => r.teamId !== team.id);
  const rival = others.find((r) => r.teamId === myTeamId) ?? others[0];
  // Kept between renders: the live points tick every second, and the chart redraws for a new list.
  const racers = useMemo(() => (rival ? [row, rival] : [row]), [row, rival]);
  const played = team.months.filter((m) => m.finished || m.live).map((m) => ({ ...m, points: m.live ? livePoints : m.points }));
  const values = played.map((m) => m.points ?? 0);
  return (
    <section className="panel">
      <div>
        <h2>Month by month</h2>
        {rival && (
          <p className="muted small">
            Running total against{' '}
            <Link className="text-link" to={paths.team(leagueId, rival.teamId)}>
              {rival.teamId === myTeamId ? 'your team' : rival.name}
            </Link>
          </p>
        )}
      </div>
      <Suspense fallback={<Skeleton height={240} />}>
        <SeasonChart standings={racers} monthLabels={summary.monthLabels} myTeamId={row.teamId} height={240} />
      </Suspense>
      <ul className="month-bars">
        {played.map((m) => (
          <li key={m.month}>
            <span>
              {m.label}
              {m.live && <span className="badge">Live</span>}
            </span>
            <DivergingBar value={m.points ?? 0} values={values} />
            <span className={`mono ${pointsTone(m.points)}`}>{fmtPts(m.points)}</span>
          </li>
        ))}
      </ul>
    </section>
  );
}

// Trades and pickups that are agreed but only count from a later month.
function Moves({ leagueId, team }) {
  return (
    <section className="panel">
      <h2>Coming changes</h2>
      <ul className="team-moves">
        {team.moves.map((move) => (
          <li key={`${move.month}-${move.spot}`}>
            <span className="badge">{move.label}</span>
            <span>
              <span className="neg">Out</span>{' '}
              <Link className="ticker-link mono strong" to={paths.stock(leagueId, move.out)}>
                {move.out}
              </Link>
            </span>
            <span>
              <span className="pos">In</span>{' '}
              <Link className="ticker-link mono strong" to={paths.stock(leagueId, move.in)}>
                {move.in}
              </Link>{' '}
              <span className="muted small">{move.inName}</span>
            </span>
          </li>
        ))}
      </ul>
    </section>
  );
}

function Stat({ label, value, hint, tone = '' }) {
  return (
    <div className="stat">
      <dt className="stat__label">{label}</dt>
      <dd className={`stat__value ${tone}`}>
        {value}
        {hint && <span className="stat__hint">{hint}</span>}
      </dd>
    </div>
  );
}

export default TeamPage;
