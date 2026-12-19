import { Link, useSearchParams } from 'react-router';
import CallPill from '../components/teams/CallPill.jsx';
import MonthStrip from '../components/teams/MonthStrip.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import ErrorState from '../components/ui/ErrorState.jsx';
import { PageSkeleton, SkeletonText } from '../components/ui/Skeleton.jsx';
import useLeague from '../hooks/useLeague.js';
import useTeamDetail from '../hooks/useTeamDetail.js';
import useTeamSheet from '../hooks/useTeamSheet.js';
import { LiveBadge, LivePrice } from '../live/index.js';
import { parseId, paths } from '../routes/paths.js';
import { headToHead, monthFromParam, monthItems, pointsTone } from '../utils/calls.js';
import { formatPrice } from '../utils/format.js';
import { fmtPts } from '../utils/points.js';
import '../styles/teams.css';

// Head-to-head: two teams side by side. The teams and the month are kept in the address
// (?a=3&b=7&month=2), so a matchup can be shared or reloaded.
function ComparePage({ leagueId, token, onUnauthorized }) {
  const { summary, standings, error, isLoading, refresh } = useLeague(leagueId, token, onUnauthorized);
  const [params, setParams] = useSearchParams();
  const put = (changes) =>
    setParams(
      (current) => {
        const next = new URLSearchParams(current);
        Object.entries(changes).forEach(([key, value]) => next.set(key, String(value)));
        return next;
      },
      { replace: true },
    );

  if (isLoading && !summary) {
    return <PageSkeleton label="Loading teams…" />;
  }
  if (!summary) {
    return <ErrorState as="h1" title="Could not load the teams" message={error} onRetry={refresh} />;
  }
  if (standings.length < 2) {
    return (
      <EmptyState
        as="h1"
        title="Two teams are needed to compare"
        action={
          <Link className="button" to={paths.leagueHome(leagueId)}>
            Go to the league
          </Link>
        }
      >
        Come back once more players have joined.
      </EmptyState>
    );
  }

  // A team missing from the address (or no longer in the league) falls back to my team against the
  // leader, or the top two for someone without a team.
  const find = (key) => standings.find((r) => r.teamId === parseId(params.get(key)));
  const besides = (row) => standings.find((r) => r.teamId !== row?.teamId);
  const mine = standings.find((r) => r.teamId === summary.myTeam?.id);
  const givenRight = find('b');
  const left = find('a') ?? (mine && mine !== givenRight ? mine : besides(givenRight));
  const right = givenRight && givenRight !== left ? givenRight : besides(left);
  const month =
    monthFromParam(params.get('month'), summary.monthLabels.length) ??
    Math.min(Math.max(summary.currentMonth, 0), summary.monthLabels.length - 1);

  return (
    <div className="compare">
      <div className="team-page__title">
        <h1>Compare teams</h1>
        <LiveBadge />
      </div>
      <div className="versus__pickers">
        <TeamSelect
          label="First team"
          standings={standings}
          value={left.teamId}
          other={right.teamId}
          onChange={(id) => put({ a: id, b: right.teamId })}
        />
        <button
          type="button"
          className="button versus__swap"
          aria-label="Swap sides"
          onClick={() => put({ a: right.teamId, b: left.teamId })}
        >
          ⇄
        </button>
        <TeamSelect
          label="Second team"
          standings={standings}
          value={right.teamId}
          other={left.teamId}
          onChange={(id) => put({ a: left.teamId, b: id })}
        />
      </div>
      <Versus
        leagueId={leagueId}
        token={token}
        summary={summary}
        left={left}
        right={right}
        month={month}
        onMonth={(index) => put({ month: index + 1 })}
      />
    </div>
  );
}

function Versus({ leagueId, token, summary, left, right, month, onMonth }) {
  const liveMonth = summary.status === 'IN_SEASON' ? summary.currentMonth : null;
  const started = liveMonth !== null || summary.status === 'COMPLETE';
  const locked = summary.status === 'COMPLETE' || (liveMonth !== null && month <= liveMonth);
  const past = locked && month !== liveMonth ? month : null;
  const leftLive = useTeamSheet(leagueId, left.teamId, liveMonth, token);
  const rightLive = useTeamSheet(leagueId, right.teamId, liveMonth, token);
  const leftPast = useTeamSheet(leagueId, left.teamId, past, token);
  const rightPast = useTeamSheet(leagueId, right.teamId, past, token);
  const record = headToHead(left, right);
  const leftPoints = leftLive.sheet ? leftLive.total : left.live;
  const rightPoints = rightLive.sheet ? rightLive.total : right.live;
  const label = summary.monthLabels[month];

  return (
    <>
      <section className="panel versus" aria-label="Head to head">
        <Side leagueId={leagueId} row={left} started={started} live={liveMonth === null ? null : leftPoints} />
        <span className="versus__tally mono" aria-hidden="true">
          {record.played > 0 ? `${record.wins}–${record.losses}` : 'vs'}
        </span>
        <Side leagueId={leagueId} row={right} started={started} live={liveMonth === null ? null : rightPoints} isRight />
        {record.played > 0 && <p className="versus__sentence">{recordSentence(record, left.name, right.name)}</p>}
      </section>

      <MonthStrip
        items={monthItems(summary, null).map((item) => withMargin(item, left, right))}
        value={month}
        onChange={onMonth}
      />

      <section className="panel">
        <h2>
          {label} {locked ? 'calls' : 'rosters'}
        </h2>
        {locked ? (
          <Calls
            leagueId={leagueId}
            left={left}
            right={right}
            a={past === null ? leftLive : leftPast}
            b={past === null ? rightLive : rightPast}
          />
        ) : (
          <Rosters leagueId={leagueId} left={left} right={right} month={month} token={token} label={label} />
        )}
      </section>

      {started && (
        <section className="panel">
          <h2>Month by month</h2>
          <table className="versus-months">
            <thead>
              <tr>
                <th className="num">
                  <span className="sr-only">{left.name}</span>
                  <span className="dot" style={{ background: left.color }} aria-hidden="true" />
                </th>
                <th className="center">Month</th>
                <th>
                  <span className="sr-only">{right.name}</span>
                  <span className="dot" style={{ background: right.color }} aria-hidden="true" />
                </th>
              </tr>
            </thead>
            <tbody>
              {left.monthly.map((points, i) => (
                <MonthRow key={summary.monthLabels[i]} label={summary.monthLabels[i]} a={points} b={right.monthly[i]} />
              ))}
              {liveMonth !== null && <MonthRow label={`${summary.monthLabels[liveMonth]} (live)`} a={leftPoints} b={rightPoints} />}
            </tbody>
            <tfoot>
              <MonthRow label="Season" a={left.total} b={right.total} />
            </tfoot>
          </table>
          {liveMonth !== null && <p className="muted small">The live month joins the season total once it is final.</p>}
        </section>
      )}
    </>
  );
}

function Side({ leagueId, row, started, live, isRight = false }) {
  return (
    <div className={`versus__team ${isRight ? 'versus__team--right' : ''}`} style={{ '--team': row.color }}>
      <Link className="text-link versus__name" to={paths.team(leagueId, row.teamId)}>
        {row.name}
      </Link>
      {started && (
        <>
          <span className="muted small">
            #{row.rank}
            {row.bot && ' · Bot'}
          </span>
          <span className={`versus__score mono ${pointsTone(row.total)}`}>{fmtPts(row.total)}</span>
        </>
      )}
      {live != null && (
        <span className="small">
          <span className={`mono ${pointsTone(live)}`}>{fmtPts(live)}</span> <span className="muted">live</span>
        </span>
      )}
    </div>
  );
}

function recordSentence({ wins, losses, ties, played }, left, right) {
  const tied = ties > 0 ? `, with ${ties} tied` : '';
  const months = `${played} ${played === 1 ? 'month' : 'months'}`;
  if (wins === losses) return `${left} and ${right} are level at ${wins} each${tied}.`;
  return wins > losses ? `${left} won ${wins} of ${months}${tied}.` : `${right} won ${losses} of ${months}${tied}.`;
}

// Under each finished month: how far ahead the first team was.
function withMargin(item, left, right) {
  const a = left.monthly[item.index];
  const b = right.monthly[item.index];
  if (a == null || b == null) return item;
  return { ...item, note: fmtPts(a - b), tone: pointsTone(a - b) };
}

function MonthRow({ label, a, b }) {
  return (
    <tr>
      <td className={`num ${a > b ? 'is-winner' : ''}`}>
        {a > b && <span className="sr-only">Ahead: </span>}
        <span className={pointsTone(a)}>{fmtPts(a)}</span>
      </td>
      <th scope="row" className="center">
        {label}
      </th>
      <td className={`mono ${b > a ? 'is-winner' : ''}`}>
        {b > a && <span className="sr-only">Ahead: </span>}
        <span className={pointsTone(b)}>{fmtPts(b)}</span>
      </td>
    </tr>
  );
}

function Calls({ leagueId, left, right, a, b }) {
  const error = a.error ?? b.error;
  if (error) {
    return (
      <p className="notice notice--error" role="alert">
        {error}
      </p>
    );
  }
  if (!a.sheet || !b.sheet) return <SkeletonText lines={6} />;
  return (
    <Spots left={left} right={right} a={a.rows} b={b.rows}>
      {(row) => (
        <>
          <Link className="ticker-link mono strong" to={paths.stock(leagueId, row.ticker)}>
            {row.ticker}
          </Link>
          <CallPill direction={row.direction} levered={row.levered} />
          <span className={`mono ${pointsTone(row.points)}`}>{fmtPts(row.points)}</span>
        </>
      )}
    </Spots>
  );
}

function Rosters({ leagueId, left, right, month, token, label }) {
  const a = useTeamDetail(leagueId, left.teamId, month, token);
  const b = useTeamDetail(leagueId, right.teamId, month, token);
  if (a.error || b.error) {
    return (
      <p className="notice notice--error" role="alert">
        {a.error ?? b.error}
      </p>
    );
  }
  if (a.team?.rosterMonth !== month || b.team?.rosterMonth !== month) return <SkeletonText lines={6} />;
  if (a.team.roster.length === 0 && b.team.roster.length === 0) {
    return <p className="muted">No stocks have been drafted yet.</p>;
  }
  return (
    <>
      <p className="muted small">Calls for {label} stay hidden until the month starts.</p>
      <Spots left={left} right={right} a={a.team.roster} b={b.team.roster}>
        {(row) => (
          <>
            <Link className="ticker-link mono strong" to={paths.stock(leagueId, row.ticker)}>
              {row.ticker}
            </Link>
            <LivePrice ticker={row.ticker} placeholder={formatPrice(row.price) || '—'} />
          </>
        )}
      </Spots>
    </>
  );
}

// Every team holds one stock in each spot, so the two rosters line up. children draws one stock.
function Spots({ left, right, a, b, children }) {
  const spots = [...new Set([...a, ...b].map((row) => row.spot))].sort((x, y) => x - y);
  return (
    <ul className="versus-spots">
      {spots.map((spot) => {
        const mine = a.find((row) => row.spot === spot);
        const theirs = b.find((row) => row.spot === spot);
        return (
          <li key={spot}>
            <p className="versus-spots__label">{(mine ?? theirs).spotLabel}</p>
            <div className="versus-spots__side" role="group" aria-label={left.name}>
              {mine && children(mine)}
            </div>
            <div className="versus-spots__side versus-spots__side--right" role="group" aria-label={right.name}>
              {theirs && children(theirs)}
            </div>
          </li>
        );
      })}
    </ul>
  );
}

function TeamSelect({ label, standings, value, other, onChange }) {
  return (
    <label className="field">
      <span className="sr-only">{label}</span>
      <select value={value} onChange={(e) => onChange(Number(e.target.value))}>
        {standings.map((row) => (
          <option key={row.teamId} value={row.teamId} disabled={row.teamId === other}>
            {row.name}
          </option>
        ))}
      </select>
    </label>
  );
}

export default ComparePage;
