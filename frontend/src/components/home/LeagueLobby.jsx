import { useState } from 'react';
import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';
import { joinLeague } from '../../services/leagueService.js';
import InviteLink from '../leagues/InviteLink.jsx';
import { MAX_TEAM_NAME, draftTime, monthCount, monthName } from '../leagues/schedule.js';
import { useToast } from '../toast/useToast.js';

// A league before its draft: who is in, when the draft is, how to bring friends, and for a visitor the
// way in and what the game is.
function LeagueLobby({ summary, token, onJoined }) {
  const { teams, leagueSize } = summary;
  const seats = Math.max(0, leagueSize - summary.acceptedCount);
  const isMember = Boolean(summary.myTeam);
  return (
    <div className="home-lobby">
      <section className="panel" aria-labelledby="home-lobby-title">
        <div className="panel__head">
          <h2 id="home-lobby-title">Who’s in</h2>
          <span className="muted small">
            {summary.acceptedCount} of {leagueSize} seats taken
          </span>
        </div>
        <ul className="home-seats">
          {teams.map((team) => (
            <li key={team.id}>
              <Link className="home-score__name" to={paths.team(summary.id, team.id)}>
                <span className="dot" style={{ background: team.color }} aria-hidden="true" />
                {team.name}
              </Link>
              {team.id === summary.myTeam?.id && <span className="badge">You</span>}
              {team.name === summary.commissionerTeamName && <span className="badge">Commissioner</span>}
              {team.ownerId != null && (
                <Link className="text-link small home-seats__owner" to={paths.user(team.ownerId)}>
                  Profile{' '}<span className="sr-only">of the owner of {team.name}</span>
                </Link>
              )}
            </li>
          ))}
          {seats > 0 && (
            <li className="home-seats__open">
              {seats} open {seats === 1 ? 'seat' : 'seats'}. Bots take any left on draft day.
            </li>
          )}
        </ul>
        <p className="muted small">
          {summary.draftAt ? `Draft ${draftTime(summary.draftAt)}. ` : 'The commissioner starts the draft. '}
          {monthCount(summary.seasonMonths)}
          {monthName(summary.firstMonth) && ` from ${monthName(summary.firstMonth)}`}.
        </p>
        {summary.inviteCode && seats > 0 && <InviteLink code={summary.inviteCode} leagueName={summary.name} />}
      </section>
      <div className="home-lobby__side">
        {!isMember && <JoinPanel summary={summary} seats={seats} token={token} onJoined={onJoined} />}
        <HowItWorks />
      </div>
    </div>
  );
}

function JoinPanel({ summary, seats, token, onJoined }) {
  const toast = useToast();
  const [teamName, setTeamName] = useState('');
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  async function ask(event) {
    event.preventDefault();
    if (!teamName.trim()) {
      setError('Give your team a name.');
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await joinLeague(summary.id, teamName.trim(), token);
      toast.success(`Request sent to ${summary.name}.`);
      await onJoined();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  if (summary.myRequest === 'PENDING') {
    return (
      <section className="panel">
        <h2>Request sent</h2>
        <p>The commissioner has to let you in before the draft. This page opens up as soon as they do.</p>
      </section>
    );
  }
  if (summary.myRequest === 'REJECTED') {
    return (
      <section className="panel">
        <h2>Request turned down</h2>
        <p>You can still join with an invite link from the commissioner.</p>
        <Link className="button" to={paths.leagues()}>
          Find another league
        </Link>
      </section>
    );
  }
  if (seats === 0) {
    return (
      <section className="panel">
        <h2>This league is full</h2>
        <p>Find another league with open seats, or start your own.</p>
        <Link className="button" to={paths.leagues()}>
          See all leagues
        </Link>
      </section>
    );
  }
  return (
    <section className="panel" aria-labelledby="home-join-title">
      <h2 id="home-join-title">Join this league</h2>
      <p className="muted">Pick a team name and the commissioner will let you in. With an invite link you are in at once.</p>
      <form className="inline-form" onSubmit={ask} noValidate>
        <input
          aria-label="Team name"
          placeholder="Your team’s name"
          value={teamName}
          maxLength={MAX_TEAM_NAME}
          aria-invalid={error ? 'true' : undefined}
          onChange={(event) => setTeamName(event.target.value)}
        />
        <button type="submit" className="button button--primary" disabled={busy}>
          {busy ? 'Sending…' : 'Ask to join'}
        </button>
      </form>
      {error && (
        <p className="field-error" role="alert">
          {error}
        </p>
      )}
    </section>
  );
}

function HowItWorks() {
  return (
    <section className="panel" aria-labelledby="home-how-title">
      <h2 id="home-how-title">How it works</h2>
      <ol className="home-how">
        <li>
          <strong>Draft six stocks.</strong> One from each group of sectors, and nobody else in the league can have them.
        </li>
        <li>
          <strong>Call each one, every month.</strong> Long if it will rise, short if it will fall, and 2x on your best idea.
        </li>
        <li>
          <strong>Score what they move.</strong> Right calls add points and wrong ones cost you. Most points at the end wins.
        </li>
      </ol>
      <Link className="text-link small" to={paths.howToPlay()}>
        Read the full rules
      </Link>
    </section>
  );
}

export default LeagueLobby;
