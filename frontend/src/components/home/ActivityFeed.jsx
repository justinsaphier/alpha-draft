import { useState } from 'react';
import { Link } from 'react-router';
import useActivitySeen from '../../hooks/useActivitySeen.js';
import useNow from '../../hooks/useNow.js';
import usePolling from '../../hooks/usePolling.js';
import { getActivity } from '../../services/homeService.js';
import { eventIcon, eventLink, mergeEvents } from '../../utils/activity.js';
import { timeAgo } from '../../utils/stockMath.js';
import Icon from '../layout/Icon.jsx';
import { useToast } from '../toast/useToast.js';
import { SkeletonText } from '../ui/Skeleton.jsx';
import EventText from './EventText.jsx';

const PAGE = 10;
const POLL_MS = 30_000;

// What has been happening in the league, newest first. "Show more" goes further back.
function ActivityFeed({ leagueId, token }) {
  const toast = useToast();
  const { markSeen } = useActivitySeen();
  const now = useNow();
  // hasMore is about the oldest page loaded, so the polls for new events leave it alone.
  const [feed, setFeed] = useState({ events: null, hasMore: false });
  const [error, setError] = useState(null);
  const [loadingMore, setLoadingMore] = useState(false);

  async function loadLatest() {
    try {
      const page = await getActivity(leagueId, { limit: PAGE }, token);
      setFeed((old) => {
        // After a long absence the new page may not reach the old ones: start over rather than leave a gap.
        const joins = old.events?.some((event) => page.events.some((fresh) => fresh.id === event.id));
        return joins ? { ...old, events: mergeEvents(page.events, old.events) } : page;
      });
      setError(null);
      markSeen(page.events);
    } catch (err) {
      setError(err.message);
    }
  }
  usePolling(loadLatest, POLL_MS, { key: leagueId });

  async function loadMore() {
    setLoadingMore(true);
    try {
      const page = await getActivity(leagueId, { limit: PAGE, before: feed.events.at(-1).id }, token);
      setFeed((old) => ({ events: mergeEvents(old.events, page.events), hasMore: page.hasMore }));
    } catch (err) {
      toast.error(err.message);
    } finally {
      setLoadingMore(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="home-activity-title">
      <h2 id="home-activity-title">League activity</h2>
      {feed.events === null && !error && <SkeletonText lines={4} />}
      {error && feed.events === null && (
        <p className="notice notice--error" role="alert">
          {error}{' '}
          <button type="button" className="text-link" onClick={loadLatest}>
            Try again
          </button>
        </p>
      )}
      {feed.events?.length === 0 && <p className="muted small">Nothing yet. Joins, picks and scores show up here.</p>}
      {feed.events?.length > 0 && (
        <ul className="home-feed">
          {feed.events.map((event) => (
            <li key={event.id}>
              <Link className="home-feed__icon" to={eventLink(event)} tabIndex={-1} aria-hidden="true">
                <Icon name={eventIcon(event)} size={15} />
              </Link>
              <div>
                <p className="home-feed__text">
                  <EventText event={event} links />
                </p>
                <p className="muted home-feed__when">
                  <time dateTime={event.at}>{timeAgo(event.at, now)}</time>
                  {event.type === 'SCORE' && event.month != null && (
                    <>
                      {' · '}
                      <Link to={eventLink(event)}>Recap</Link>
                    </>
                  )}
                </p>
              </div>
            </li>
          ))}
        </ul>
      )}
      {feed.hasMore && (
        <button type="button" className="button button--quiet" onClick={loadMore} disabled={loadingMore}>
          {loadingMore ? 'Loading…' : 'Show more'}
        </button>
      )}
    </section>
  );
}

export default ActivityFeed;
