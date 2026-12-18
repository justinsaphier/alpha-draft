import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';
import StockLink from './StockLink.jsx';

// The last few picks, newest first.
function RecentPicks({ picks, leagueId, byTicker, onOpen }) {
  return (
    <>
      <h2>Latest picks</h2>
      {picks.length === 0 && <p className="muted">No picks yet.</p>}
      <ol className="dr-feed">
        {picks.slice(0, 10).map((pick) => (
          <li key={pick.overall}>
            <span className="dr-feed__number">#{pick.overall}</span>
            <span className="dr-swatch" style={{ '--team': pick.teamColor }} aria-hidden="true" />
            <span className="dr-feed__text">
              <Link className="text-link" to={paths.team(leagueId, pick.teamId)}>
                {pick.teamName}
              </Link>{' '}
              took <StockLink leagueId={leagueId} ticker={pick.ticker} onOpen={onOpen} className="mono strong" />
              <span className="muted small"> {byTicker.get(pick.ticker)?.name}</span>
            </span>
          </li>
        ))}
      </ol>
    </>
  );
}

export default RecentPicks;
