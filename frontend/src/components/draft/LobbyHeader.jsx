import AddToCalendarButton from '../insights/AddToCalendarButton.jsx';
import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';
import { draftTime } from '../leagues/schedule.js';
import useSecondsUntil from './useSecondsUntil.js';

// The top of the lobby: how long until the draft, or how it will start.
function LobbyHeader({ draft, offset, leagueId, league, canManage, request }) {
  const left = useSecondsUntil(draft.draftAt, offset);
  const isPlaying = draft.myTeamId != null;
  const settings = (label) => (
    <Link className="text-link" to={paths.leagueSettings(leagueId)}>
      {label}
    </Link>
  );
  return (
    <section className="dr-lobby">
      <div>
        <h1>{left === 0 ? 'The draft is about to start' : left == null ? 'Waiting for the draft' : 'The draft starts in'}</h1>
        {left > 0 && <Units seconds={left} />}
        <p className="muted">
          {left > 0 && `${draftTime(draft.draftAt)}, your time. It starts by itself. `}
          {left === 0 && 'Stay here: the board opens by itself. '}
          {left == null && !canManage && 'There is no draft time yet. The commissioner sets one or starts the draft by hand.'}
          {left == null && canManage && <>There is no draft time yet. {settings('Set one or start the draft in Settings')}</>}
          {left != null && canManage && settings('Change the time or start now in Settings')}
        </p>
        <AddToCalendarButton league={league} events={['draft']} />
      </div>
      <p className="dr-lobby__tip">
        {isPlaying &&
          'Get ready: open a stock to read up on it, and queue two or three for every round. If you miss a pick, your queue fills in.'}
        {!isPlaying && request === 'PENDING' && 'Your request to join is waiting for the commissioner. You can build a queue once you’re in.'}
        {!isPlaying && request !== 'PENDING' && (
          <>
            You don’t have a team here yet.{' '}
            <Link className="text-link" to={paths.leagues()}>
              Ask for a place from the league list
            </Link>
            .
          </>
        )}
      </p>
    </section>
  );
}

function Units({ seconds }) {
  const units = [
    ['days', Math.floor(seconds / 86_400)],
    ['hours', Math.floor((seconds % 86_400) / 3600)],
    ['min', Math.floor((seconds % 3600) / 60)],
    ['sec', seconds % 60],
  ];
  return (
    <div className="dr-units" role="timer" aria-label="Time until the draft">
      {units
        .filter(([label, value]) => label !== 'days' || value > 0)
        .map(([label, value]) => (
          <span key={label} className="dr-unit">
            <span className="dr-unit__value">{String(value).padStart(2, '0')}</span>
            <span className="dr-unit__label">{label}</span>
          </span>
        ))}
    </div>
  );
}

export default LobbyHeader;
