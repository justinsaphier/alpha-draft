import { useState } from 'react';
import { Link } from 'react-router';
import { paths } from '../routes/paths.js';
import { joinLeague } from '../services/leagueService.js';

const STATUS_LABELS = {
  REGISTRATION: 'Open for sign-ups',
  DRAFTING: 'Drafting',
  PRESEASON: 'Draft complete',
  IN_SEASON: 'In season',
  COMPLETE: 'Season complete',
};

const MY_STATUS = {
  ACCEPTED: 'You play in this league',
  PENDING: 'Your request is waiting for the admin',
  REJECTED: 'Your request was turned down',
};

// Every league: where it is in its season, whether you are in it, and a way to ask to join.
// currentId is the league last opened, which is highlighted.
function LeaguesPage({ leagues, currentId, token, onChanged }) {
  if (leagues.length === 0) {
    return (
      <section className="panel">
        <h2>Leagues</h2>
        <p className="muted">There are no leagues yet. The admin creates them.</p>
      </section>
    );
  }
  return (
    <div className="stack">
      <header className="page-header">
        <h1>Leagues</h1>
        <p>Play in as many leagues as you like. Each one has its own draft, calls and standings.</p>
      </header>
      <ul className="league-cards">
        {leagues.map((league) => (
          <LeagueCard
            key={league.id}
            league={league}
            isCurrent={league.id === currentId}
            token={token}
            onChanged={onChanged}
          />
        ))}
      </ul>
    </div>
  );
}

function LeagueCard({ league, isCurrent, token, onChanged }) {
  const [teamName, setTeamName] = useState('');
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  const canJoin = league.status === 'REGISTRATION' && !league.myStatus;

  async function join(event) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await joinLeague(league.id, teamName, token);
      setTeamName('');
      await onChanged();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <li className={`panel league-card ${isCurrent ? 'is-current' : ''}`}>
      <div className="panel__head">
        <h2>{league.name}</h2>
        <span className="badge">{STATUS_LABELS[league.status] ?? league.status}</span>
      </div>
      <p className="muted small">
        {league.acceptedCount} of {league.leagueSize} places taken · {league.seasonMonths}-month season
        {league.firstMonth ? ` from ${league.firstMonth}` : ''}
      </p>
      {league.champion && (
        <p className="champion">
          <span aria-hidden="true">🏆</span> Champion: <strong>{league.champion}</strong>
        </p>
      )}
      {league.myStatus && (
        <p className={league.myStatus === 'REJECTED' ? 'notice notice--error' : 'notice'}>
          {MY_STATUS[league.myStatus]}
          {league.myTeamName && league.myStatus === 'ACCEPTED' ? ` as ${league.myTeamName}.` : '.'}
        </p>
      )}
      {canJoin && (
        <form className="inline-form" onSubmit={join}>
          <input
            aria-label={`Team name for ${league.name}`}
            placeholder="Team name"
            value={teamName}
            maxLength={40}
            onChange={(e) => setTeamName(e.target.value)}
          />
          <button type="submit" className="button button--primary" disabled={busy}>
            {busy ? 'Sending…' : 'Request to join'}
          </button>
        </form>
      )}
      {error && <p className="notice notice--error" role="alert">{error}</p>}
      <div className="actions">
        <Link className="button" to={paths.leagueHome(league.id)}>
          Open league<span className="sr-only">: {league.name}</span>
        </Link>
      </div>
    </li>
  );
}

export default LeaguesPage;
