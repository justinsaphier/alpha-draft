import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';
import { pointsTone } from '../../utils/calls.js';
import { monthWord } from '../../utils/homeActions.js';
import { fmtPts, statusSentence } from '../../utils/points.js';
import { ordinal } from '../leagues/nextStep.js';

// Your team at the top of the league home: name, place, season points and this month's, which tick with
// the live prices. row is your line in the standings and score your line on the live scoreboard.
function HomeHero({ summary, row, score, board }) {
  const team = summary.myTeam;
  const started = summary.finalizedMonths > 0;
  const live = board?.live && score ? score : null;
  // Before the first month is scored there is no official place yet, so show the one right now.
  const rank = started ? row?.rank : live?.seasonRank;
  const moved = started && live && live.seasonRank !== rank;
  const lastMonth = summary.finalizedMonths - 1;

  return (
    <header className="home-hero" style={team ? { '--team': team.color } : undefined}>
      <div className="home-hero__who">
        <p className="eyebrow">{summary.name}</p>
        <h1>{team ? <Link to={paths.team(summary.id, team.id)}>{team.name}</Link> : summary.name}</h1>
        <p className="muted">{statusSentence(summary)}</p>
        {summary.champion && (
          <p className="champion">
            <span aria-hidden="true">🏆</span> Champion: <strong>{summary.champion}</strong>
          </p>
        )}
      </div>
      {team && row && (started || live) && (
        <dl className="home-hero__stats">
          <div className="stat">
            <dt className="stat__label">{summary.status === 'COMPLETE' ? 'Finished' : 'Rank'}</dt>
            <dd className="stat__value">
              {rank == null ? '—' : ordinal(rank)}
              <span className="stat__hint">of {summary.teams.length}</span>
            </dd>
            {moved && (
              <dd className={`home-hero__note ${live.seasonRank < rank ? 'pos' : 'neg'}`}>{ordinal(live.seasonRank)} with this month so far</dd>
            )}
          </div>
          <div className="stat">
            <dt className="stat__label">Season points</dt>
            <dd className={`stat__value ${pointsTone(row.total)}`}>{fmtPts(row.total)}</dd>
            {live && started && <dd className="home-hero__note muted">{fmtPts(live.seasonPoints)} with this month</dd>}
          </div>
          {live ? (
            <div className="stat home-hero__live">
              <dt className="stat__label">{monthWord(summary, board.month)}, live</dt>
              <dd className={`stat__value ${pointsTone(live.monthPoints)}`}>{fmtPts(live.monthPoints)}</dd>
              <dd className="home-hero__note muted">
                {ordinal(live.rank)} of {board.teams.length} this month
              </dd>
            </div>
          ) : (
            <div className="stat">
              <dt className="stat__label">{monthWord(summary, lastMonth)}</dt>
              <dd className={`stat__value ${pointsTone(row.monthly[lastMonth])}`}>{fmtPts(row.monthly[lastMonth])}</dd>
            </div>
          )}
        </dl>
      )}
    </header>
  );
}

export default HomeHero;
