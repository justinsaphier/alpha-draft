import { timeAgo } from '../../utils/stockMath.js';
import { SkeletonText } from '../ui/Skeleton.jsx';

// The latest stories about a company. Links only: the story belongs to whoever wrote it. Without a
// news source there are no headlines, just the link to Yahoo Finance.
function Headlines({ card, limit = 5 }) {
  const stories = (card.headlines ?? []).slice(0, limit);
  return (
    <section className="headlines" aria-label={`${card.ticker} news`}>
      {(card.newsAvailable || stories.length > 0) && <h3 className="insight-label">Headlines</h3>}
      {card.newsPending && stories.length === 0 && (
        <div role="status">
          <span className="sr-only">Loading headlines…</span>
          <SkeletonText lines={3} />
        </div>
      )}
      {stories.length > 0 && (
        <ul className="headlines__list">
          {stories.map((story) => (
            <li key={story.url}>
              <a href={story.url} target="_blank" rel="noreferrer">
                {story.title}
              </a>
              <span className="headlines__meta">{[story.source, timeAgo(story.at)].filter(Boolean).join(' · ')}</span>
            </li>
          ))}
        </ul>
      )}
      {card.newsAvailable && !card.newsPending && stories.length === 0 && (
        <p className="muted small">{card.newsStale ? 'Headlines are not loading right now.' : 'No headlines in the past week.'}</p>
      )}
      <a className="text-link headlines__more" href={card.moreNewsUrl} target="_blank" rel="noreferrer">
        {stories.length > 0 ? 'More news' : `${card.ticker} news`} on Yahoo Finance <span aria-hidden="true">↗</span>
      </a>
    </section>
  );
}

export default Headlines;
