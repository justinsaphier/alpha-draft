import { useState } from 'react';
import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';
import { monthWord } from '../../utils/homeActions.js';
import { fmtPts } from '../../utils/points.js';
import { recall, recapClosedKey, remember } from '../../utils/remembered.js';
import Icon from '../layout/Icon.jsx';
import { ordinal } from '../leagues/nextStep.js';

// The last month to be scored: your points, your place, and the way to its recap. Closing it lasts until
// the next month is scored. row is your standings row, or undefined for someone without a team.
function RecapCard({ summary, row }) {
  const month = summary.finalizedMonths - 1;
  const key = recapClosedKey(summary.id, month);
  const [closed, setClosed] = useState(() => recall(key) !== null);
  if (month < 0 || closed) return null;
  const name = monthWord(summary, month);
  const moved = row?.previousRank == null ? 0 : row.previousRank - row.rank;

  return (
    <section className="home-recap" aria-label={`${name} results`}>
      <div className="home-action__text">
        <strong>{row ? `${name} was scored: ${fmtPts(row.monthly[month])} points` : `The ${name} recap is out`}</strong>
        <span className="muted small">
          {row
            ? `You are ${ordinal(row.rank)} of ${summary.teams.length}${moved > 0 ? `, up ${moved}` : moved < 0 ? `, down ${-moved}` : ''}. The ${name} recap is out.`
            : 'Who won the month, and which calls made the difference.'}
        </span>
      </div>
      <Link className="button" to={paths.recap(summary.id, month + 1)}>
        Read the recap
      </Link>
      <button
        type="button"
        className="home-close"
        aria-label={`Hide the ${name} results`}
        onClick={() => {
          remember(key);
          setClosed(true);
        }}
      >
        <Icon name="close" size={16} />
      </button>
    </section>
  );
}

export default RecapCard;
