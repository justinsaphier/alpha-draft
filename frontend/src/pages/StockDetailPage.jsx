import { Link, useParams } from 'react-router';
import { useAuth } from '../auth/useAuth.js';
import BlurbEditor from '../components/stock/BlurbEditor.jsx';
import CompanyBlurb from '../components/stock/CompanyBlurb.jsx';
import Headlines from '../components/stock/Headlines.jsx';
import LeagueStockPanel from '../components/stock/LeagueStockPanel.jsx';
import OwnerChip from '../components/stock/OwnerChip.jsx';
import PriceHistory from '../components/stock/PriceHistory.jsx';
import ReturnChips from '../components/stock/ReturnChips.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import ErrorState from '../components/ui/ErrorState.jsx';
import { Skeleton, SkeletonText } from '../components/ui/Skeleton.jsx';
import useStockCard from '../hooks/useStockCard.js';
import { LiveBadge, LivePrice } from '../live/index.js';
import { paths } from '../routes/paths.js';
import { formatPrice, formatTradeDate } from '../utils/format.js';
import { formatReturn } from '../utils/stockMath.js';
import '../styles/stocks.css';

// One stock: its live price, chart, what the company does and what has happened to it lately. At
// /leagues/:leagueId/stocks/:ticker it also shows who has it and every call made on it; at
// /stocks/:ticker (leagueId null) it leaves the league out.
function StockDetailPage({ leagueId = null }) {
  const { ticker: typed = '' } = useParams();
  const ticker = typed.toUpperCase();
  const { token, isAdmin } = useAuth();
  const { card, error, errorStatus, reload } = useStockCard(ticker, leagueId, token);
  const backTo = leagueId == null ? paths.allStocks() : paths.stocks(leagueId);

  if (errorStatus === 404 && !card) {
    return (
      <EmptyState
        as="h1"
        title={`No stock called ${ticker}`}
        action={
          <Link className="button button--primary" to={backTo}>
            See every stock
          </Link>
        }
      >
        It may be mistyped, or not in the S&amp;P 500 pool.
      </EmptyState>
    );
  }

  return (
    <>
      <Link className="text-link stock-page__back" to={backTo}>
        Back to the stock pool
      </Link>
      <header className="stock-page__header">
        <div className="stock-page__who">
          <div className="title-with-badge">
            <h1>
              <span className="mono">{ticker}</span> {card && <span className="stock-page__name">{card.name}</span>}
            </h1>
            {card?.league && <OwnerChip leagueId={leagueId} owner={card.league.owner} />}
          </div>
          {card ? (
            <p className="muted">{[card.sector, card.profile.industry].filter(Boolean).join(' · ')}</p>
          ) : (
            !error && <Skeleton width={220} />
          )}
        </div>
        <div className="stock-page__quote">
          <LivePrice
            className="stock-page__price"
            ticker={ticker}
            showChange
            showPercent
            placeholder={formatPrice(card?.recentAction.lastClose) || '—'}
          />
          <LiveBadge />
        </div>
        {card?.league?.canAdd && (
          <Link className="button button--primary" to={paths.moves(leagueId, ticker)}>
            Add {ticker}
          </Link>
        )}
      </header>

      <div className="stock-page">
        <div className="stock-page__main">
          <PriceHistory ticker={ticker} token={token} />
          {leagueId != null && <LeagueStockPanel leagueId={leagueId} ticker={ticker} token={token} />}
        </div>
        <div className="stock-page__side">
          {error && <ErrorState title={`Could not load ${ticker}`} message={error} onRetry={reload} />}
          {!card && !error && (
            <div className="panel" role="status">
              <span className="sr-only">Loading {ticker}…</span>
              <SkeletonText lines={8} />
            </div>
          )}
          {card && (
            <>
              <section className="panel" aria-labelledby="stock-action-title">
                <h2 id="stock-action-title">Recent action</h2>
                <p>{card.recentAction.summary}</p>
                <ReturnChips action={card.recentAction} />
                <Range action={card.recentAction} />
              </section>
              <section className="panel" aria-labelledby="stock-about-title">
                <h2 id="stock-about-title">About the company</h2>
                <CompanyBlurb profile={card.profile} name={card.name} />
                <Facts profile={card.profile} />
                {isAdmin && (
                  <BlurbEditor key={ticker} ticker={ticker} profile={card.profile} token={token} onSaved={reload} />
                )}
              </section>
              <section className="panel" aria-label="News">
                <Headlines card={card} limit={5} />
              </section>
            </>
          )}
        </div>
      </div>
    </>
  );
}

// The rest of the price record. Until a full year is stored, the high and low say since when.
function Range({ action }) {
  if (action.lastClose == null) {
    return null;
  }
  const span = action.fullYear ? '52-week' : `Since ${formatTradeDate(action.since)},`;
  return (
    <dl className="facts">
      <Fact label={`Close on ${formatTradeDate(action.lastCloseDate)}`} value={formatPrice(action.lastClose)} />
      <Fact label={`${span} high`} value={`${formatPrice(action.high)} (${formatReturn(action.pctFromHigh)} from it)`} />
      <Fact label={`${span} low`} value={`${formatPrice(action.low)} (${formatReturn(action.pctFromLow)} from it)`} />
      <Fact label="This year" value={action.ytd == null ? null : formatReturn(action.ytd)} />
      {action.days > 1 && <Fact label="Days closed higher" value={`${action.upDays} of the last ${action.days}`} />}
    </dl>
  );
}

function Facts({ profile }) {
  return (
    <dl className="facts">
      <Fact label="Headquarters" value={profile.headquarters} />
      <Fact label="Founded" value={profile.founded} />
    </dl>
  );
}

function Fact({ label, value }) {
  return value ? (
    <div>
      <dt>{label}</dt>
      <dd>{value}</dd>
    </div>
  ) : null;
}

export default StockDetailPage;
