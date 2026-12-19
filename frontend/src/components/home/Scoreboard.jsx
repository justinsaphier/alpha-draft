import { useState } from 'react';
import { Link } from 'react-router';
import useRankMotion from '../../hooks/useRankMotion.js';
import { LiveBadge } from '../../live/index.js';
import { paths } from '../../routes/paths.js';
import '../../styles/teams.css';
import { pointsTone } from '../../utils/calls.js';
import { fmtPts } from '../../utils/points.js';
import DivergingBar from '../charts/DivergingBar.jsx';
import Icon from '../layout/Icon.jsx';
import CallResults from '../teams/CallResults.jsx';

const CALLS_NOTE = { CARRIED_OVER: 'Calls carried over', BOT: 'Bot' };

// This month's scores for the whole league. The points follow the live prices, so teams pass each other
// as you watch. A team opens to show its six calls. board comes from useScoreboard().
function Scoreboard({ board, myTeamId }) {
  const [openId, setOpenId] = useState(null);
  const listRef = useRankMotion();
  const points = board.teams.map((team) => team.monthPoints);

  return (
    <section className="panel" aria-labelledby="home-scoreboard-title">
      <div className="panel__head">
        <div>
          <h2 id="home-scoreboard-title">{board.label} scoreboard</h2>
          <p className="muted small">Points so far this month. Open a team to see its calls.</p>
        </div>
        <LiveBadge />
      </div>
      <div className="home-score__labels" aria-hidden="true">
        <span>Team</span>
        <span>Month</span>
        <span className="home-score__season">Season</span>
      </div>
      <ol className="home-score" ref={listRef}>
        {board.teams.map((team) => {
          const open = openId === team.teamId;
          const panelId = `home-score-${team.teamId}`;
          const note = CALLS_NOTE[team.calls];
          return (
            <li key={team.teamId} data-key={team.teamId} className={`home-score__team${team.teamId === myTeamId ? ' is-mine' : ''}`}>
              <div className="home-score__row">
                <span className="rank">{team.rank}</span>
                <span className="home-score__who">
                  <Link className="home-score__name" to={paths.team(board.leagueId, team.teamId)}>
                    <span className="dot" style={{ background: team.color }} aria-hidden="true" />
                    {team.name}
                  </Link>
                  <span className="home-score__note">
                    {team.teamId === myTeamId && <strong>You</strong>}
                    {note}
                  </span>
                </span>
                <span className="home-score__bar">
                  <DivergingBar value={team.monthPoints} values={points} />
                </span>
                <span className={`home-score__points ${pointsTone(team.monthPoints)}`}>
                  <span className="sr-only">This month</span>{' '}
                  {fmtPts(team.monthPoints)}
                </span>
                <span className="home-score__season num">
                  <span className="sr-only">Season</span>{' '}
                  {fmtPts(team.seasonPoints)}
                </span>
                <button
                  type="button"
                  className="home-score__toggle"
                  aria-expanded={open}
                  aria-controls={panelId}
                  aria-label={`${team.name}’s calls`}
                  onClick={() => setOpenId(open ? null : team.teamId)}
                >
                  <Icon name="chevronDown" size={16} />
                </button>
              </div>
              {open && (
                <div className="home-score__calls" id={panelId}>
                  {team.rows.length > 0 ? (
                    <CallResults leagueId={board.leagueId} sheet={{ label: board.label, finished: false }} rows={team.rows} total={team.monthPoints} />
                  ) : (
                    <p className="muted small">This team has no calls this month.</p>
                  )}
                  {myTeamId != null && team.teamId !== myTeamId && (
                    <Link className="text-link small" to={`${paths.compare(board.leagueId)}?a=${myTeamId}&b=${team.teamId}`}>
                      Compare with your team
                    </Link>
                  )}
                </div>
              )}
            </li>
          );
        })}
      </ol>
    </section>
  );
}

export default Scoreboard;
