import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';
import '../../styles/stocks.css';

// Who has a stock in a league: a chip in the team's colour that opens the team, or "Available".
// owner: { teamId, name, color, mine } or null.
function OwnerChip({ leagueId, owner }) {
  if (!owner) {
    return <span className="owner-chip owner-chip--free">Available</span>;
  }
  return (
    <Link className="owner-chip" to={paths.team(leagueId, owner.teamId)} title={owner.name}>
      <span className="owner-chip__dot" style={{ background: owner.color }} aria-hidden="true" />
      <span className="owner-chip__name">{owner.name}</span>
      {owner.mine && <span className="owner-chip__you">You</span>}
    </Link>
  );
}

export default OwnerChip;
