import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { monthName } from '../components/leagues/schedule.js';
import PriceRefreshPanel from '../components/PriceRefreshPanel.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import { Skeleton } from '../components/ui/Skeleton.jsx';
import usePrices from '../hooks/usePrices.js';
import { leagueStatusLabel } from '../leagues/status.js';
import { paths } from '../routes/paths.js';
import { getSiteStats } from '../services/inviteService.js';
import { formatTradeDate } from '../utils/format.js';
import '../styles/leagues.css';

// /admin, for the site admin: the site at a glance, closing prices, the stock pool, and every league
// with a link to its settings, where a league is run.
function AdminPage({ leagues, token, onUnauthorized }) {
  const { status, refreshError, startRefresh } = usePrices(token, true, onUnauthorized);
  return (
    <div className="lg-page">
      <header className="page-header">
        <h1>Site admin</h1>
        <p>You can open and run any league from its settings.</p>
      </header>

      <SiteStats token={token} refreshing={Boolean(status?.running)} />

      <div className="lg-pair">
        <PriceRefreshPanel status={status} error={refreshError} onRefresh={startRefresh} />
        <section className="panel" aria-labelledby="pool-title">
          <h2 id="pool-title">Stock pool</h2>
          <p className="panel__text">The stocks every league drafts from. Add, edit or remove them there.</p>
          <div className="actions">
            <Link className="button" to={paths.allStocks()}>
              Open the stock pool
            </Link>
          </div>
        </section>
      </div>

      <section className="lg-section" aria-labelledby="leagues-title">
        <div className="lg-card__head">
          <h2 id="leagues-title">All leagues</h2>
          <Link className="button" to={paths.newLeague()}>
            Create a league
          </Link>
        </div>
        {leagues.length === 0 ? (
          <EmptyState title="No leagues yet">The first one anybody creates shows up here.</EmptyState>
        ) : (
          <ul className="lg-rows">
            {leagues.map((league) => (
              <li key={league.id}>
                <div className="grow">
                  <p className="strong lg-break">
                    <Link to={paths.leagueHome(league.id)}>{league.name}</Link>
                    <span className="badge">{leagueStatusLabel(league.status)}</span>
                  </p>
                  <p className="muted small lg-break">
                    {league.acceptedCount} of {league.leagueSize} players
                    {league.firstMonth && ` · From ${monthName(league.firstMonth)}`}
                    {league.commissionerTeamName ? ` · Run by ${league.commissionerTeamName}` : ' · No commissioner, so you run it'}
                  </p>
                </div>
                <Link className="button" to={paths.leagueSettings(league.id)}>
                  Settings{' '}<span className="sr-only">for {league.name}</span>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}

// Loaded again when a price refresh finishes, since the last price date then moves.
function SiteStats({ token, refreshing }) {
  const [stats, setStats] = useState(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let cancelled = false;
    getSiteStats(token).then(
      (next) => {
        if (cancelled) return;
        setStats(next);
        setFailed(false);
      },
      () => {
        if (!cancelled) setFailed(true);
      },
    );
    return () => {
      cancelled = true;
    };
  }, [token, refreshing]);

  if (failed && !stats) {
    return <p className="notice notice--error">The site’s numbers could not be loaded. Reload the page to try again.</p>;
  }
  const byStatus = stats?.leaguesByStatus ?? {};
  const playing = (byStatus.DRAFTING ?? 0) + (byStatus.PRESEASON ?? 0) + (byStatus.IN_SEASON ?? 0);
  const tiles = [
    { label: 'Accounts', value: stats?.users },
    { label: 'Leagues', value: stats?.leagues, note: `${playing} playing, ${byStatus.REGISTRATION ?? 0} open` },
    { label: 'Player teams', value: stats?.playerTeams },
    { label: 'Stocks', value: stats?.stocks },
    { label: 'Prices up to', value: stats && (formatTradeDate(stats.lastPriceDate) || 'None yet') },
  ];
  return (
    <dl className="lg-stats">
      {tiles.map(({ label, value, note }) => (
        <div key={label}>
          <dt>{label}</dt>
          <dd>{stats ? value : <Skeleton width={56} height={22} />}</dd>
          {stats && note && <dd className="muted small">{note}</dd>}
        </div>
      ))}
    </dl>
  );
}

export default AdminPage;
