import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router';
import Icon from '../components/layout/Icon.jsx';
import Avatar from '../components/profile/Avatar.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import ErrorState from '../components/ui/ErrorState.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import { paths } from '../routes/paths.js';
import { getTrophyTable } from '../services/accountService.js';
import '../styles/account.css';

// Players ranked by how many leagues they have won, each with the leagues themselves.
function TrophiesPage({ token, onUnauthorized }) {
  const [rows, setRows] = useState(null);
  const [error, setError] = useState(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    getTrophyTable(token)
      .then((next) => {
        if (cancelled) return;
        setRows(next ?? []);
        setError(null);
      })
      .catch((err) => {
        if (err.status === 401) onUnauthorized?.();
        if (!cancelled) setError(err.message);
      });
    return () => {
      cancelled = true;
    };
  }, [token, onUnauthorized, attempt]);

  const retry = useCallback(() => {
    setError(null);
    setAttempt((n) => n + 1);
  }, []);

  if (error && !rows) return <ErrorState as="h1" title="Could not load the trophies" message={error} onRetry={retry} />;
  if (!rows) return <PageSkeleton label="Loading the trophy room…" />;
  if (rows.length === 0) {
    return (
      <EmptyState
        as="h1"
        title="The trophy room is waiting"
        icon={<Icon name="trophy" />}
        action={
          <Link className="button button--primary" to={paths.leagues()}>
            See the leagues
          </Link>
        }
      >
        No league has finished yet, so no trophies have been won. The winner of each finished league takes one.
      </EmptyState>
    );
  }

  return (
    <>
      <div className="page-header">
        <h1>Trophy room</h1>
        <p>The winner of each finished league takes a trophy.</p>
      </div>
      <section className="panel" aria-label="Players by leagues won">
        <ol className="trophy-table">
          {rows.map((row) => (
            <li key={row.userId}>
              <span className="trophy-table__rank">
                <span className="sr-only">Rank </span>
                {row.rank}
              </span>
              <div className="trophy-table__player">
                <Avatar name={row.name} color={row.avatarColor} />
                <div>
                  <Link className="text-link strong" to={paths.user(row.userId)}>
                    {row.name}
                  </Link>
                  {row.credentials && <p className="muted small">{row.credentials}</p>}
                </div>
              </div>
              <ul className="trophy-table__leagues small">
                {(row.trophies ?? []).map((t) => (
                  <li key={t.leagueId}>
                    {t.teamId == null ? (
                      <>
                        <span className="strong">{t.leagueName}</span> with {t.teamName}
                      </>
                    ) : (
                      <>
                        <Link className="text-link" to={paths.standings(t.leagueId)}>
                          {t.leagueName}
                        </Link>{' '}
                        with{' '}
                        <Link className="text-link" to={paths.team(t.leagueId, t.teamId)}>
                          {t.teamName}
                        </Link>
                      </>
                    )}
                  </li>
                ))}
              </ul>
              <span className="trophy-table__wins">
                <Icon name="trophy" size={18} />
                {row.wins}
                <span className="sr-only">{row.wins === 1 ? ' league won' : ' leagues won'}</span>
              </span>
            </li>
          ))}
        </ol>
      </section>
    </>
  );
}

export default TrophiesPage;
