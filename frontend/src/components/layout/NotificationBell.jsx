import { useState } from 'react';
import { Link } from 'react-router';
import { useAuth } from '../../auth/useAuth.js';
import useActivitySeen from '../../hooks/useActivitySeen.js';
import useNow from '../../hooks/useNow.js';
import usePolling from '../../hooks/usePolling.js';
import { paths } from '../../routes/paths.js';
import { getMyActivity } from '../../services/homeService.js';
import '../../styles/bell.css';
import { eventIcon, eventLink, unseenEvents } from '../../utils/activity.js';
import { timeAgo } from '../../utils/stockMath.js';
import Icon from './Icon.jsx';
import { usePopover } from './usePopover.js';

const POLL_MS = 60_000;
const SHOWN = 10;

// The bell in the header: how much has happened in your leagues since you last looked, and a menu of the
// latest, each leading to its page. Opening it marks everything in it as seen; reading a league's own
// feed does the same for that league.
function NotificationBell() {
  const { token } = useAuth();
  const { seen, markSeen } = useActivitySeen();
  const now = useNow(60_000);
  const { isOpen, close, rootRef, buttonProps, panelProps } = usePopover();
  const [events, setEvents] = useState([]);
  // What was new when the menu was opened, so the dots stay while you read.
  const [newIds, setNewIds] = useState(() => new Set());

  async function load() {
    try {
      const next = await getMyActivity(token);
      if (Array.isArray(next)) setEvents(next);
    } catch {
      // Only a badge: the next round tries again.
    }
  }
  usePolling(load, POLL_MS);

  const unseen = unseenEvents(events, seen, now);
  const count = unseen.length > 9 ? '9+' : unseen.length;

  function toggle() {
    if (!isOpen) {
      setNewIds(new Set(unseen.map((event) => event.id)));
      markSeen(events);
    }
    buttonProps.onClick();
  }

  return (
    <div className="bell" ref={rootRef}>
      <button
        {...buttonProps}
        onClick={toggle}
        className="bell__button"
        aria-label={unseen.length > 0 ? `League news, ${count} new` : 'League news'}
      >
        <Icon name="bell" />
        {unseen.length > 0 && (
          <span className="bell__count" aria-hidden="true">
            {count}
          </span>
        )}
      </button>
      {isOpen && (
        <div {...panelProps} className="popover bell__panel">
          <p className="popover__heading">League news</p>
          {events.length === 0 ? (
            <p className="popover__empty">Nothing yet. News from your leagues shows up here.</p>
          ) : (
            <ul className="popover__list">
              {events.slice(0, SHOWN).map((event) => (
                <li key={event.id}>
                  <Link className={`bell__item${newIds.has(event.id) ? ' is-new' : ''}`} to={eventLink(event)} onClick={() => close()}>
                    <Icon name={eventIcon(event)} size={16} />
                    <span className="bell__text">
                      {newIds.has(event.id) && <span className="sr-only">New:&nbsp;</span>}
                      {event.message}
                      <span className="bell__meta">
                        {event.leagueName} · {timeAgo(event.at, now)}
                      </span>
                    </span>
                  </Link>
                </li>
              ))}
            </ul>
          )}
          <div className="popover__footer">
            <Link className="popover__action" to={paths.leagues()} onClick={() => close()}>
              <Icon name="leagues" size={16} /> My leagues
            </Link>
          </div>
        </div>
      )}
    </div>
  );
}

export default NotificationBell;
