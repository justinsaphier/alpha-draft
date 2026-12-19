import { Link } from 'react-router';
import { LiveBadge, LivePrice } from '../../live/index.js';
import { paths } from '../../routes/paths.js';
import '../../styles/teams.css';
import { formatPrice } from '../../utils/format.js';
import CallResults from '../teams/CallResults.jsx';

// Your stocks with live prices. While a month is live, each one with its call and the points it is
// making; otherwise just what you hold.
function RosterPanel({ summary, board, score }) {
  const leagueId = summary.id;
  const live = board?.live && score?.rows?.length > 0;
  const roster = summary.myTeam.roster;
  if (!live && roster.length === 0) return null;
  return (
    <section className="panel" aria-labelledby="home-roster-title">
      <div className="panel__head">
        <h2 id="home-roster-title">Your roster</h2>
        <LiveBadge />
      </div>
      {live ? (
        <CallResults leagueId={leagueId} sheet={{ label: board.label, finished: false }} rows={score.rows} total={score.monthPoints} />
      ) : (
        <ul className="home-roster">
          {roster.map((row) => (
            <li key={row.ticker}>
              <span className="home-roster__stock">
                <Link className="ticker-link mono strong" to={paths.stock(leagueId, row.ticker)}>
                  {row.ticker}
                </Link>
                <span className="call-results__name">{row.name}</span>
              </span>
              <LivePrice ticker={row.ticker} showPercent placeholder={formatPrice(row.price) || '—'} />
            </li>
          ))}
        </ul>
      )}
      <div className="home-links">
        <Link className="text-link small" to={paths.team(leagueId, summary.myTeam.id)}>
          Your team page
        </Link>
        {(summary.status === 'PRESEASON' || summary.status === 'IN_SEASON') && (
          <Link className="text-link small" to={paths.moves(leagueId)}>
            Add or drop a stock
          </Link>
        )}
      </div>
    </section>
  );
}

export default RosterPanel;
