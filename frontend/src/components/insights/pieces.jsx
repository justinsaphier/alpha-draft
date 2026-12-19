import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';
import { pointsTone } from '../../utils/calls.js';
import { fmtPts } from '../../utils/points.js';

// A sentence from the backend with its team and stock names as links.
export function RichLine({ leagueId, line }) {
  return line.parts.map((part, i) => {
    if (part.teamId != null) {
      return (
        <Link key={i} className="text-link insight-name" to={paths.team(leagueId, part.teamId)}>
          {part.text}
        </Link>
      );
    }
    if (part.ticker) {
      return (
        <Link key={i} className="text-link mono insight-name" to={paths.stock(leagueId, part.ticker)}>
          {part.text}
        </Link>
      );
    }
    return <span key={i}>{part.text}</span>;
  });
}

// A team's colour, name and who runs it, both linked.
export function TeamTag({ leagueId, team, mine = false, owner = true }) {
  return (
    <span className="insight-team">
      <span className="dot" style={{ background: team.color }} aria-hidden="true" />
      <span className="insight-team__text">
        <span className="insight-team__line">
          <Link className="ticker-link insight-name" to={paths.team(leagueId, team.id)}>
            {team.name}
          </Link>
          {mine && <span className="badge">You</span>}
        </span>
        {owner &&
          (team.ownerId != null ? (
            <Link className="ticker-link insight-team__owner" to={paths.user(team.ownerId)}>
              {team.ownerName}
            </Link>
          ) : (
            <span className="insight-team__owner">Bot</span>
          ))}
      </span>
    </span>
  );
}

// "Short WMT 2x" with the stock linked.
export function CallTag({ leagueId, call }) {
  return (
    <span className="insight-call">
      <span className={`pill pill--${call.direction === 'SHORT' ? 'short' : 'long'}`}>{call.direction === 'SHORT' ? 'Short' : 'Long'}</span>
      <Link className="ticker-link mono strong" to={paths.stock(leagueId, call.ticker)}>
        {call.ticker}
      </Link>
      {call.levered && <span className="insight-twice">2x</span>}
    </span>
  );
}

export function Points({ value }) {
  return <span className={`mono ${pointsTone(value)}`}>{fmtPts(value)}</span>;
}

// How many places a team moved, as an arrow and in words for screen readers.
export function Move({ places }) {
  if (!places) {
    return (
      <span className="insight-move muted">
        <span aria-hidden="true">–</span>
        <span className="sr-only">No change</span>
      </span>
    );
  }
  const up = places > 0;
  return (
    <span className={`insight-move mono ${up ? 'pos' : 'neg'}`}>
      <span aria-hidden="true">
        {up ? '▲' : '▼'}
        {Math.abs(places)}
      </span>
      <span className="sr-only">
        {up ? 'Up' : 'Down'} {Math.abs(places)}
      </span>
    </span>
  );
}
