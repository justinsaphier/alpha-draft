import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';
import { boardOf } from './draftMath.js';
import StockLink from './StockLink.jsx';

// After the draft: every team as it was drafted, your own first, and the way on to the season.
function DraftRecap({ draft, leagueId, byTicker, canManage, onOpen }) {
  const { teams } = boardOf(draft.picks);
  const isPlaying = draft.myTeamId != null;
  const isMine = (team) => team.id === draft.myTeamId;
  const ordered = [...teams.filter(isMine), ...teams.filter((team) => !isMine(team))];
  const isFresh = draft.status === 'PRESEASON';
  return (
    <>
      <section className="dr-done">
        <div>
          <h1>{isFresh ? 'The draft is complete' : 'Draft results'}</h1>
          <p className="muted">
            {isFresh && isPlaying && 'Next: call each of your stocks long or short for the first month, and put 2x on one.'}
            {isFresh && !isPlaying && 'Every team has its six stocks.'}
            {!isFresh && 'Every team as it was drafted. Trades and moves since then are not shown here.'}
          </p>
        </div>
        <div className="dr-done__actions">
          {isPlaying && draft.status !== 'COMPLETE' && (
            <Link className="button button--primary" to={paths.calls(leagueId)}>
              {isFresh ? 'Set your first calls' : 'Go to your calls'}
            </Link>
          )}
          {isFresh && canManage && (
            <Link className="button" to={paths.leagueSettings(leagueId)}>
              Start the season in Settings
            </Link>
          )}
          {!isFresh && (
            <Link className="button" to={paths.standings(leagueId)}>
              See the standings
            </Link>
          )}
        </div>
      </section>
      <section aria-labelledby="draft-rosters">
        <h2 id="draft-rosters">Rosters</h2>
        <ul className="dr-rosters">
          {ordered.map((team) => (
            <li key={team.id} className={`panel${isMine(team) ? ' is-mine' : ''}`} style={{ '--team': team.color }}>
              <h3 className="dr-rosters__team">
                <Link className="text-link" to={paths.team(leagueId, team.id)}>
                  {team.name}
                </Link>
                {isMine(team) && <span className="badge">you</span>}
              </h3>
              <dl className="dr-rosters__spots">
                {draft.picks
                  .filter((p) => p.teamId === team.id && p.ticker)
                  .map((pick) => (
                    <div key={pick.overall}>
                      <dt>{pick.spotLabel}</dt>
                      <dd>
                        <StockLink leagueId={leagueId} ticker={pick.ticker} onOpen={onOpen} className="mono strong" />
                        <span className="dr-rosters__name">{byTicker.get(pick.ticker)?.name}</span>
                        <span className="muted small">#{pick.overall}</span>
                      </dd>
                    </div>
                  ))}
              </dl>
            </li>
          ))}
        </ul>
      </section>
    </>
  );
}

export default DraftRecap;
