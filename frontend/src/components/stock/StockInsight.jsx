import { Link } from 'react-router';
import useStockCard from '../../hooks/useStockCard.js';
import { LivePrice, useLiveQuote } from '../../live/index.js';
import { paths } from '../../routes/paths.js';
import { formatPrice } from '../../utils/format.js';
import { withLivePoint } from '../../utils/stockMath.js';
import ErrorState from '../ui/ErrorState.jsx';
import { Skeleton, SkeletonText } from '../ui/Skeleton.jsx';
import CompanyBlurb from './CompanyBlurb.jsx';
import Headlines from './Headlines.jsx';
import OwnerChip from './OwnerChip.jsx';
import ReturnChips from './ReturnChips.jsx';
import Sparkline from './Sparkline.jsx';
import '../../styles/stocks.css';

// The stock card: who the company is, how the stock has moved lately, a small chart and recent
// headlines. Shown in the draft room's stock drawer, on stock pages and in the stock pool.
//   ticker    the stock, e.g. "AAPL" (required)
//   name      company name, if the caller already has it (shown while the card loads)
//   sector    sector, if the caller already has it
//   leagueId  league context (ownership in that league), or null
//   token     the signed-in token, for API calls
//   compact   true in narrow places (the draft drawer): fewer sections, a smaller chart
//   bare      true on the stock's own page, which has its own header and full-size chart
// One request loads it all, and a card opened before shows at once.
function StockInsight({ ticker, name = null, sector = null, leagueId = null, token, compact = false, bare = false }) {
  const { card, error, isLoading, reload } = useStockCard(ticker, leagueId, token);
  const company = card?.name ?? name;
  return (
    <section
      className={`stock-insight${compact ? ' stock-insight--compact' : ''}${bare ? ' stock-insight--bare' : ''}`}
      aria-label={`${ticker} details`}
      aria-busy={isLoading || undefined}
    >
      {!bare && (
        <header className="stock-insight__header">
          <div className="stock-insight__who">
            <p className="stock-insight__title">
              <strong className="mono">{ticker}</strong>
              {card?.league && <OwnerChip leagueId={card.league.leagueId} owner={card.league.owner} />}
            </p>
            {company && <p className="stock-insight__name">{company}</p>}
            <p className="muted small">{[card?.sector ?? sector, card?.profile?.industry].filter(Boolean).join(' · ') || 'Stock'}</p>
          </div>
          <LivePrice
            className="stock-insight__price"
            ticker={ticker}
            showPercent
            placeholder={formatPrice(card?.recentAction?.lastClose) || '—'}
          />
        </header>
      )}
      {error && <ErrorState title={`Could not load ${ticker}`} message={error} onRetry={reload} />}
      {isLoading && <InsightSkeleton compact={compact} />}
      {card && <InsightBody card={card} compact={compact} bare={bare} leagueId={leagueId} />}
    </section>
  );
}

function InsightBody({ card, compact, bare, leagueId }) {
  const quote = useLiveQuote(card.ticker);
  const action = card.recentAction;
  return (
    <>
      <CompanyBlurb profile={card.profile} name={card.name} />
      <div className="stock-insight__action">
        {!bare && <Sparkline points={withLivePoint(card.sparkline, quote)} height={compact ? 56 : 88} label="Past 3 months" />}
        <ReturnChips action={action} />
        <p className="stock-insight__summary">{action.summary}</p>
        {action.days > 1 && (
          <p className="muted small">
            Closed higher on {action.upDays} of the last {action.days} trading days.
          </p>
        )}
      </div>
      <Headlines card={card} limit={compact ? 3 : 5} />
      {!bare && (
        <Link className="text-link stock-insight__more" to={leagueId == null ? paths.anyStock(card.ticker) : paths.stock(leagueId, card.ticker)}>
          Open the {card.ticker} page
        </Link>
      )}
    </>
  );
}

function InsightSkeleton({ compact }) {
  return (
    <div className="stock-insight__loading" role="status">
      <span className="sr-only">Loading the stock card…</span>
      <SkeletonText lines={3} />
      <Skeleton height={compact ? 56 : 88} />
      <Skeleton height={44} />
    </div>
  );
}

export default StockInsight;
