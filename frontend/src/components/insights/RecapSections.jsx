import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';
import { fmtPts } from '../../utils/points.js';
import { finishWithMarket } from '../../utils/recap.js';
import DivergingBar from '../charts/DivergingBar.jsx';
import { CallTag, Move, Points, RichLine, TeamTag } from './pieces.jsx';

// The parts of a recap under its headlines. teams is the recap's teams by id.

export function MyMonth({ leagueId, recap, row }) {
  return (
    <section className="panel my-month">
      <h2>Your month</h2>
      <p className="my-month__points">
        <Points value={row.points} />
        <span className="muted small">
          #{row.rank} of {recap.table.length}
        </span>
      </p>
      <dl className="my-month__facts">
        <div>
          <dt>Calls right</dt>
          <dd>
            {row.right} of {row.calls}
          </dd>
        </div>
        {row.beatMarket != null && (
          <div>
            <dt>Beat the market</dt>
            <dd className={row.beatMarket ? 'pos' : 'neg'}>{row.beatMarket ? 'Yes' : 'No'}</dd>
          </div>
        )}
        {row.best && (
          <div>
            <dt>Best call</dt>
            <dd>
              <CallTag leagueId={leagueId} call={row.best} /> <Points value={row.best.points} />
            </dd>
          </div>
        )}
        {row.worst && (
          <div>
            <dt>Worst call</dt>
            <dd>
              <CallTag leagueId={leagueId} call={row.worst} /> <Points value={row.worst.points} />
            </dd>
          </div>
        )}
      </dl>
      <Link className="button" to={`${paths.team(leagueId, row.teamId)}?month=${recap.month + 1}`}>
        See your what-if card
      </Link>
    </section>
  );
}

export function Awards({ leagueId, awards, teams }) {
  if (awards.length === 0) return null;
  return (
    <section>
      <h2>Awards</h2>
      <ul className="award-grid">
        {awards.map((award) => (
          <li key={`${award.title}-${award.teamId}`} className="award" style={{ '--team': teams[award.teamId].color }}>
            <h3 className="award__title">{award.title}</h3>
            <Link className="ticker-link award__team" to={paths.team(leagueId, award.teamId)}>
              {teams[award.teamId].name}
            </Link>
            <p className="muted small">
              <RichLine leagueId={leagueId} line={award.line} />
            </p>
          </li>
        ))}
      </ul>
    </section>
  );
}

export function CallList({ leagueId, teams, title, calls, empty }) {
  return (
    <section className="panel">
      <h2>{title}</h2>
      {calls.length === 0 ? (
        <p className="muted">{empty}</p>
      ) : (
        <ol className="call-ranks">
          {calls.map((call) => (
            <li key={`${call.teamId}-${call.ticker}`}>
              <div className="call-ranks__what">
                <CallTag leagueId={leagueId} call={call} />
                <span className="muted small">
                  {call.name || call.ticker} moved {fmtPts(call.returnPct)}%
                </span>
                <Link className="text-link small" to={paths.team(leagueId, call.teamId)}>
                  {teams[call.teamId].name}
                </Link>
              </div>
              <span className="call-ranks__points">
                <Points value={call.points} />
              </span>
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}

// Everyone's month in order, with the market where it would have finished.
export function Finish({ leagueId, recap, teams }) {
  const values = [...recap.table.map((row) => row.points), ...(recap.market ? [recap.market.points] : [])];
  return (
    <section className="panel">
      <div>
        <h2>How {recap.label} finished</h2>
        {recap.market && (
          <p className="muted small">
            The grey row is the market: the average S&amp;P 500 stock moved {fmtPts(recap.market.averageReturnPct)}%, held
            long in all six spots with a 2x on one.
          </p>
        )}
      </div>
      <div className="table-wrap">
        <table className="insight-table">
          <thead>
            <tr>
              <th scope="col">#</th>
              <th scope="col">Team</th>
              <th scope="col" className="insight-table__wide">
                <span className="sr-only">Points as a bar</span>
              </th>
              <th scope="col" className="num">
                Points
              </th>
              <th scope="col" className="num insight-table__wide">
                Right
              </th>
              <th scope="col" className="num">
                Season
              </th>
            </tr>
          </thead>
          <tbody>
            {finishWithMarket(recap).map(({ row, market }) =>
              market ? (
                <tr key="market" className="is-market">
                  <td aria-hidden="true">–</td>
                  <td>The market</td>
                  <td className="insight-table__wide insight-table__bar">
                    <DivergingBar value={market.points} values={values} />
                  </td>
                  <td className="num mono">{fmtPts(market.points)}</td>
                  <td className="insight-table__wide" />
                  <td />
                </tr>
              ) : (
                <tr key={row.teamId} className={row.teamId === recap.myTeamId ? 'is-selected' : undefined}>
                  <td>
                    <span className={`rank rank--${row.rank}`}>{row.rank}</span>
                  </td>
                  <td>
                    <TeamTag leagueId={leagueId} team={teams[row.teamId]} mine={row.teamId === recap.myTeamId} />
                  </td>
                  <td className="insight-table__wide insight-table__bar">
                    <DivergingBar value={row.points} values={values} />
                  </td>
                  <td className="num">
                    <Points value={row.points} />
                  </td>
                  <td className="num insight-table__wide">
                    {row.right}/{row.calls}
                  </td>
                  <td className="num">
                    #{row.seasonRank} <Move places={row.move} />
                  </td>
                </tr>
              ),
            )}
          </tbody>
        </table>
      </div>
    </section>
  );
}

export function Matchup({ leagueId, matchup, teams }) {
  if (!matchup) return null;
  const { winner, loser, gap } = matchup;
  return (
    <section className="panel">
      <h2>Matchup of the month</h2>
      <div className="duel">
        {[winner, loser].map((side) => (
          <div key={side.teamId} className="duel__side" style={{ '--team': teams[side.teamId].color }}>
            <TeamTag leagueId={leagueId} team={teams[side.teamId]} />
            <span className="duel__score">
              <Points value={side.points} />
            </span>
            {side.bestCall && (
              <span className="duel__call small">
                Best: <CallTag leagueId={leagueId} call={side.bestCall} />
              </span>
            )}
          </div>
        ))}
      </div>
      <p className="muted small">
        {gap < 0.05 ? 'Nothing between them.' : `Only ${gap.toFixed(1)} points in it.`}{' '}
        <Link className="text-link" to={`${paths.compare(leagueId)}?a=${winner.teamId}&b=${loser.teamId}`}>
          Compare the teams
        </Link>
      </p>
    </section>
  );
}

export function DraftWatch({ leagueId, draft, teams, label }) {
  const picks = [
    { title: 'Steal', hint: 'Late pick, big points', pick: draft.steal },
    { title: 'Bust', hint: 'Early pick, costly so far', pick: draft.bust },
  ].filter((entry) => entry.pick);
  return (
    <section className="panel">
      <div>
        <h2>Draft steals and busts</h2>
        <p className="muted small">Points each pick has made for the team that drafted it, through {label}.</p>
      </div>
      {picks.length === 0 ? (
        <p className="muted">No pick stands out yet.</p>
      ) : (
        <ul className="draft-watch">
          {picks.map(({ title, hint, pick }) => (
            <li key={title}>
              <span className="draft-watch__title">
                {title} <span className="muted small">{hint}</span>
              </span>
              <span>
                <Link className="ticker-link mono strong" to={paths.stock(leagueId, pick.ticker)}>
                  {pick.ticker}
                </Link>{' '}
                <span className="muted small">
                  Round {pick.round}, pick {pick.overall} by{' '}
                  <Link className="text-link" to={paths.team(leagueId, pick.teamId)}>
                    {teams[pick.teamId].name}
                  </Link>
                </span>
              </span>
              <Points value={pick.points} />
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
