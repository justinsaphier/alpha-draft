import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';

// An activity event's sentence. With links, each team and ticker in it opens its page.
function EventText({ event, links = false }) {
  if (!links || !event.parts) return event.message;
  return event.parts.map((part, index) => {
    if (part.teamId != null) {
      return (
        <Link key={index} to={paths.team(event.leagueId, part.teamId)}>
          {part.text}
        </Link>
      );
    }
    if (part.ticker) {
      return (
        <Link key={index} className="mono" to={paths.stock(event.leagueId, part.ticker)}>
          {part.text}
        </Link>
      );
    }
    return part.text;
  });
}

export default EventText;
