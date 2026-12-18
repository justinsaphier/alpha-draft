import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import ConfirmDialog from '../components/leagues/ConfirmDialog.jsx';
import { nextStep, sortMyLeagues } from '../components/leagues/nextStep.js';
import { MAX_TEAM_NAME, draftTime, inviteCodeFrom, monthCount, monthName } from '../components/leagues/schedule.js';
import { useToast } from '../components/toast/useToast.js';
import EmptyState from '../components/ui/EmptyState.jsx';
import { leagueStatusLabel, myLeagues } from '../leagues/status.js';
import { paths } from '../routes/paths.js';
import { getLeagueOverview, leaveLeague } from '../services/inviteService.js';
import { joinLeague } from '../services/leagueService.js';
import '../styles/leagues.css';

// How often the cards check for news (your pick, a new request) while the page is in view.
const REFRESH_MS = 30_000;

// /leagues: your leagues, each with the one thing to do next, then the ways into another: start one,
// use an invite code, or ask to join an open league. currentId is the league last opened.
function LeaguesPage({ leagues, currentId, token, onChanged }) {
  const { overviewById, now } = useOverview(token, leagues);
  const mine = sortMyLeagues(myLeagues(leagues), overviewById, now);
  const mineIds = new Set(mine.map(({ id }) => id));
  const others = leagues.filter(({ id }) => !mineIds.has(id));
  const open = others.filter((league) => league.status === 'REGISTRATION' && league.acceptedCount < league.leagueSize);
  const rest = others.filter((league) => !open.includes(league));

  return (
    <div className="lg-page">
      <header className="page-header lg-header">
        <div>
          <h1>My leagues</h1>
          <p>Play in as many as you like. Each has its own draft, calls and standings.</p>
        </div>
        <Link className="button button--primary" to={paths.newLeague()}>
          Create a league
        </Link>
      </header>

      {mine.length > 0 ? (
        <ul className="lg-cards">
          {mine.map((league) => (
            <MyLeagueCard
              key={league.id}
              league={league}
              overview={overviewById.get(league.id)}
              now={now}
              isCurrent={league.id === currentId}
              token={token}
              onChanged={onChanged}
            />
          ))}
        </ul>
      ) : (
        <EmptyState
          title="You’re not in a league yet"
          action={
            <Link className="button button--primary" to={paths.newLeague()}>
              Start your own
            </Link>
          }
        >
          Start one and invite your friends, enter an invite code, or ask to join an open league below.
        </EmptyState>
      )}

      <JoinWithCode />

      <section className="lg-section" aria-labelledby="open-title">
        <h2 id="open-title">Open leagues</h2>
        {open.length > 0 ? (
          <ul className="lg-cards">
            {open.map((league) => (
              <OpenLeagueCard key={league.id} league={league} token={token} onChanged={onChanged} />
            ))}
          </ul>
        ) : (
          <p className="muted">No other league is taking players right now. You can always start your own.</p>
        )}
      </section>

      {rest.length > 0 && (
        <details className="lg-section lg-others">
          <summary>
            {rest.length} other {rest.length === 1 ? 'league' : 'leagues'} to look at
          </summary>
          <ul className="lg-rows">
            {rest.map((league) => (
              <li key={league.id}>
                <Link to={paths.leagueHome(league.id)}>{league.name}</Link>
                <span className="muted small">
                  {leagueStatusLabel(league.status)}
                  {league.champion && ` · Champion: ${league.champion}`}
                </span>
              </li>
            ))}
          </ul>
        </details>
      )}
    </div>
  );
}

// What each of your leagues needs, reloaded every half minute while the page is in view, and the time
// the countdowns are measured from. If it can't be loaded, the cards make do with the league list.
function useOverview(token, leagues) {
  const [rows, setRows] = useState([]);
  const [now, setNow] = useState(() => Date.now());

  useEffect(() => {
    let cancelled = false;
    async function load() {
      setNow(Date.now());
      try {
        const next = await getLeagueOverview(token);
        if (!cancelled) setRows(next ?? []);
      } catch {
        // Keep what is on screen; the next round tries again.
      }
    }
    load();
    const whenVisible = () => {
      if (document.visibilityState !== 'hidden') load();
    };
    const timer = setInterval(whenVisible, REFRESH_MS);
    document.addEventListener('visibilitychange', whenVisible);
    return () => {
      cancelled = true;
      clearInterval(timer);
      document.removeEventListener('visibilitychange', whenVisible);
    };
    // A changed league list (one joined or left) loads it again too.
  }, [token, leagues]);

  const overviewById = useMemo(() => new Map(rows.map((row) => [row.leagueId, row])), [rows]);
  return { overviewById, now };
}

function MyLeagueCard({ league, overview, now, isCurrent, token, onChanged }) {
  if (league.myStatus === 'PENDING') {
    return <PendingCard league={league} token={token} onChanged={onChanged} />;
  }
  const step = nextStep(league, overview, now);
  return (
    <li className={`lg-card${step.urgent ? ' is-urgent' : ''}${isCurrent ? ' is-current' : ''}`}>
      <CardHead league={league} />
      <p className="muted small lg-break">
        You’re {league.myTeamName}
        {league.isCommissioner && ' · Commissioner'}
      </p>
      <div className="lg-card__step">
        <p className="lg-card__text">
          {league.status === 'COMPLETE' && league.champion && <span aria-hidden="true">🏆 </span>}
          {step.text}
        </p>
        {step.detail && <p className="muted small">{step.detail}</p>}
      </div>
      <div className="lg-card__actions">
        <Link className={`button${step.urgent ? ' button--primary' : ''}`} to={step.to}>
          {step.action}
          <span className="sr-only">: {league.name}</span>
        </Link>
        {league.status === 'REGISTRATION' && league.inviteCode && league.acceptedCount < league.leagueSize && (
          <Link className="button button--quiet" to={paths.leagueSettings(league.id)}>
            Invite friends{' '}<span className="sr-only">to {league.name}</span>
          </Link>
        )}
      </div>
    </li>
  );
}

function CardHead({ league }) {
  return (
    <div className="lg-card__head">
      <h3 className="lg-card__name">
        <Link to={paths.leagueHome(league.id)}>{league.name}</Link>
      </h3>
      <span className="badge">{leagueStatusLabel(league.status)}</span>
    </div>
  );
}

function PendingCard({ league, token, onChanged }) {
  const toast = useToast();
  const [asking, setAsking] = useState(false);

  async function withdraw() {
    await leaveLeague(league.id, token);
    setAsking(false);
    toast.success(`You’re no longer asking to join ${league.name}.`);
    await onChanged();
  }

  return (
    <li className="lg-card">
      <CardHead league={league} />
      <div className="lg-card__step">
        <p className="lg-card__text">Waiting for the commissioner</p>
        <p className="muted small lg-break">You asked to join as {league.myTeamName}.</p>
      </div>
      <div className="lg-card__actions">
        <button type="button" className="button button--quiet" onClick={() => setAsking(true)}>
          Take back the request{' '}<span className="sr-only">to join {league.name}</span>
        </button>
      </div>
      {asking && (
        <ConfirmDialog
          title="Take back your request?"
          confirmLabel="Take it back"
          onConfirm={withdraw}
          onCancel={() => setAsking(false)}
        >
          <p>You can ask to join {league.name} again while it is open.</p>
        </ConfirmDialog>
      )}
    </li>
  );
}

// Takes a pasted invite link or just the code, and opens the invite.
function JoinWithCode() {
  const navigate = useNavigate();
  const [text, setText] = useState('');
  const [error, setError] = useState(null);

  function open(event) {
    event.preventDefault();
    const code = inviteCodeFrom(text);
    if (!code) {
      setError('Paste the invite link, or type its code.');
      return;
    }
    navigate(paths.join(code));
  }

  return (
    <section className="lg-section" aria-labelledby="code-title">
      <h2 id="code-title">Join with an invite</h2>
      <form className="lg-code" onSubmit={open} noValidate>
        <input
          aria-label="Invite link or code"
          placeholder="Paste a link or type a code"
          autoComplete="off"
          autoCapitalize="characters"
          spellCheck={false}
          value={text}
          aria-invalid={error ? 'true' : undefined}
          aria-describedby={error ? 'code-error' : undefined}
          onChange={(event) => {
            setText(event.target.value);
            setError(null);
          }}
        />
        <button type="submit" className="button">
          Open invite
        </button>
      </form>
      {error && (
        <p id="code-error" className="field-error" role="alert">
          {error}
        </p>
      )}
    </section>
  );
}

function OpenLeagueCard({ league, token, onChanged }) {
  const toast = useToast();
  const [asking, setAsking] = useState(false);
  const [teamName, setTeamName] = useState('');
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  const seats = league.leagueSize - league.acceptedCount;

  async function ask(event) {
    event.preventDefault();
    if (!teamName.trim()) {
      setError('Give your team a name.');
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await joinLeague(league.id, teamName.trim(), token);
      toast.success(`Request sent to ${league.name}.`);
      await onChanged();
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  }

  return (
    <li className="lg-card">
      <div className="lg-card__head">
        <h3 className="lg-card__name">
          <Link to={paths.leagueHome(league.id)}>{league.name}</Link>
        </h3>
        <span className="badge">
          {seats} {seats === 1 ? 'seat' : 'seats'} left
        </span>
      </div>
      <p className="muted small lg-break">
        {monthCount(league.seasonMonths)} from {monthName(league.firstMonth) || 'a month to be set'}
        {league.draftAt && ` · Draft ${draftTime(league.draftAt)}`}
        {league.commissionerTeamName && ` · Run by ${league.commissionerTeamName}`}
      </p>
      {league.myStatus === 'REJECTED' && (
        <p className="notice">Your request was turned down. You can still join with an invite link.</p>
      )}
      {!league.myStatus && !asking && (
        <div className="lg-card__actions">
          <button type="button" className="button" onClick={() => setAsking(true)}>
            Ask to join{' '}<span className="sr-only">{league.name}</span>
          </button>
        </div>
      )}
      {!league.myStatus && asking && (
        <form className="lg-code" onSubmit={ask} noValidate>
          <input
            autoFocus
            aria-label={`Team name for ${league.name}`}
            placeholder="Your team’s name"
            value={teamName}
            maxLength={MAX_TEAM_NAME}
            onChange={(event) => setTeamName(event.target.value)}
          />
          <button type="submit" className="button button--primary" disabled={busy}>
            {busy ? 'Sending…' : 'Send request'}
          </button>
        </form>
      )}
      {error && (
        <p className="field-error" role="alert">
          {error}
        </p>
      )}
    </li>
  );
}

export default LeaguesPage;
