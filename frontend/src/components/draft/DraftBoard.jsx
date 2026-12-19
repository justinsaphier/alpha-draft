import { useMemo } from 'react';
import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';
import { boardOf } from './draftMath.js';
import StockLink from './StockLink.jsx';

// Teams across, rounds down. The arrow beside each round shows which way the snake runs.
function DraftBoard({ draft, leagueId, onOpen }) {
  const { teams, rows } = useMemo(() => boardOf(draft.picks), [draft.picks]);
  const isLive = draft.status === 'DRAFTING';
  const inRoom = new Set(isLive ? draft.teamsInRoom : []);
  const labels = new Map(draft.rounds.map((r) => [r.round, r.label]));
  return (
    <>
      <h2>Draft board</h2>
      <div className="dr-board-wrap" tabIndex={0} role="region" aria-label="Draft board, scrolls sideways">
        <table className="dr-board">
          <thead>
            <tr>
              <th scope="col" className="dr-board__round">
                <span className="sr-only">Round</span>
              </th>
              {teams.map((team) => (
                <th key={team.id} scope="col" style={{ '--team': team.color }} className={team.id === draft.myTeamId ? 'is-mine' : undefined}>
                  <Link className="text-link" to={paths.team(leagueId, team.id)}>
                    {team.name}
                  </Link>
                  {team.id === draft.myTeamId && <span className="dr-board__note">You</span>}
                  {team.id !== draft.myTeamId && inRoom.has(team.id) && <span className="dr-board__note dr-here">In the room</span>}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr key={row.round}>
                <th scope="row" className="dr-board__round" title={labels.get(row.round)}>
                  {row.round} <span aria-hidden="true">{row.round % 2 === 1 ? '→' : '←'}</span>
                </th>
                {row.cells.map((pick, i) => {
                  const isNow = isLive && pick?.overall === draft.currentOverall;
                  const classes = [pick?.ticker && 'is-filled', isNow && 'is-now', teams[i].id === draft.myTeamId && 'is-mine'];
                  return (
                    <td key={teams[i].id} style={{ '--team': teams[i].color }} className={classes.filter(Boolean).join(' ') || undefined}>
                      {pick?.ticker && <StockLink leagueId={leagueId} ticker={pick.ticker} onOpen={onOpen} />}
                      {isNow && <span className="dr-board__now">On the clock</span>}
                      {pick && <span className="dr-board__pick">#{pick.overall}</span>}
                    </td>
                  );
                })}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}

export default DraftBoard;
