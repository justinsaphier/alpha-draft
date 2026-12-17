import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { paths } from '../routes/paths.js';
import { getTrophyTable } from '../services/accountService.js';

// Players ranked by how many leagues they have won.
function TrophiesPage({ token, onUnauthorized }) {
  const [rows, setRows] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    let cancelled = false;
    getTrophyTable(token)
      .then((next) => {
        if (!cancelled) setRows(next ?? []);
      })
      .catch((err) => {
        if (err.status === 401) onUnauthorized?.();
        if (!cancelled) setError(err.message);
      });
    return () => {
      cancelled = true;
    };
  }, [token, onUnauthorized]);

  if (error) return <p role="alert" className="notice notice--error">Could not load the trophies: {error}</p>;
  if (!rows) return <p className="loading">Loading the trophy table…</p>;

  return (
    <section className="panel">
      <h1>Trophy table</h1>
      <p className="muted small">The winner of each finished league takes a trophy.</p>
      {rows.length === 0 ? (
        <p className="empty">No league has finished yet, so no trophies have been won.</p>
      ) : (
        <div className="table-wrap">
          <table className="standings">
            <thead>
              <tr>
                <th>#</th>
                <th>Player</th>
                <th>Credentials</th>
                <th className="num">Leagues won</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.userId}>
                  <td>{row.rank}</td>
                  <td>
                    <Link className="text-link" to={paths.user(row.userId)}>
                      {row.name}
                    </Link>
                  </td>
                  <td className="muted">{row.credentials || '—'}</td>
                  <td className="num strong">
                    <span aria-hidden="true">🏆</span> {row.wins}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

export default TrophiesPage;
