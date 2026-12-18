import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router';
import { useAuth } from '../auth/useAuth.js';
import AuthPanel from '../components/auth/AuthPanel.jsx';
import SessionNotice from '../components/auth/SessionNotice.jsx';
import { draftTime, monthCount, pickTimerLabel, seasonSpan, teamErrors } from '../components/leagues/schedule.js';
import TeamFields from '../components/leagues/TeamFields.jsx';
import { useToast } from '../components/toast/useToast.js';
import EmptyState from '../components/ui/EmptyState.jsx';
import ErrorState from '../components/ui/ErrorState.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import { firstFreeColor } from '../constants/teamColors.js';
import { useLeagueList } from '../leagues/useLeagueList.js';
import { paths } from '../routes/paths.js';
import { clearReturnTo, peekReturnTo, rememberReturnTo } from '../routes/returnTo.js';
import { joinByInvite, previewInvite } from '../services/inviteService.js';
import '../styles/leagues.css';

// /join/:inviteCode, where an invite link leads. Everyone sees what the league is. A visitor signs up
// or in right here (the link is remembered, so signing in elsewhere comes back too); a signed-in
// player names their team and is in.
function JoinLeaguePage() {
  const { inviteCode } = useParams();
  const { pathname } = useLocation();
  const { isSignedIn, token } = useAuth();
  const { preview, error, reload } = usePreview(inviteCode, token);

  const isDead = error?.status === 404;

  // A link that does not work is forgotten again, or signing in would lead back to it.
  useEffect(() => {
    if (isDead) {
      if (peekReturnTo() === pathname) clearReturnTo();
    } else if (!isSignedIn) {
      rememberReturnTo(pathname);
    }
  }, [isDead, isSignedIn, pathname]);

  if (isDead) {
    return (
      <EmptyState
        as="h1"
        title="This invite link doesn’t work"
        action={
          <Link className="button button--primary" to={isSignedIn ? paths.leagues() : paths.home()}>
            {isSignedIn ? 'Go to your leagues' : 'Go to Alpha Draft'}
          </Link>
        }
      >
        It may be mistyped, or the commissioner made a new one. Ask whoever sent it for the latest link.
      </EmptyState>
    );
  }
  if (error) {
    return <ErrorState as="h1" title="Could not open the invite" message={error.message} onRetry={reload} />;
  }
  if (!preview) {
    return <PageSkeleton label="Opening your invite…" />;
  }

  return (
    <div className="join">
      <LeaguePreview preview={preview} />
      <NextMove
        key={preview.leagueId}
        preview={preview}
        inviteCode={inviteCode}
        isSignedIn={isSignedIn}
        token={token}
        onStale={reload}
      />
    </div>
  );
}

// The invite's league, loaded again when the visitor signs in, since it then also says whether they
// are already in it. The last answer stays on screen meanwhile.
function usePreview(code, token) {
  const [loaded, setLoaded] = useState({ code: null, preview: null, error: null });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    previewInvite(code, token, controller.signal).then(
      (preview) => {
        if (!controller.signal.aborted) setLoaded({ code, preview, error: null });
      },
      (error) => {
        if (!controller.signal.aborted) setLoaded({ code, preview: null, error });
      },
    );
    return () => controller.abort();
  }, [code, token, attempt]);

  function reload() {
    setLoaded({ code: null, preview: null, error: null });
    setAttempt((n) => n + 1);
  }
  const current = loaded.code === code ? loaded : { preview: null, error: null };
  return { preview: current.preview, error: current.error, reload };
}

function LeaguePreview({ preview }) {
  const facts = [
    { term: 'Season', value: `${seasonSpan(preview.firstMonth, preview.seasonMonths)} (${monthCount(preview.seasonMonths)})` },
    { term: 'Draft', value: preview.draftAt ? draftTime(preview.draftAt) : 'When the commissioner starts it' },
    { term: 'Time per pick', value: pickTimerLabel(preview.pickSeconds) },
    { term: 'Seats left', value: `${preview.seatsLeft} of ${preview.leagueSize}` },
  ];
  return (
    <section className="join__pitch">
      <p className="eyebrow">League invite</p>
      <h1 className="lg-break">You’re invited to {preview.name}</h1>
      <p className="muted">
        {preview.commissionerTeamName && `${preview.commissionerTeamName} runs this league. `}
        Draft six S&amp;P 500 stocks, call each one long or short every month, and race your friends up the standings.
      </p>
      <dl className="lg-facts">
        {facts.map(({ term, value }) => (
          <div key={term}>
            <dt>{term}</dt>
            <dd>{value}</dd>
          </div>
        ))}
      </dl>
      {preview.teams.length > 0 && (
        <>
          <h2 className="lg-spaced">Already in</h2>
          <ul className="team-chips">
            {preview.teams.map((team) => (
              <li key={team.name}>
                <span className="dot" style={{ background: team.color }} aria-hidden="true" />
                <span className="lg-break">{team.name}</span>
              </li>
            ))}
          </ul>
        </>
      )}
    </section>
  );
}

// The card beside the preview: the one thing this person can do with the invite.
function NextMove({ preview, inviteCode, isSignedIn, token, onStale }) {
  if (preview.myStatus === 'ACCEPTED') {
    return (
      <MoveCard title="You’re already in">
        <p className="muted">You play in {preview.name}.</p>
        <Link className="button button--primary" to={paths.leagueHome(preview.leagueId)}>
          Go to the league
        </Link>
      </MoveCard>
    );
  }
  if (preview.status !== 'REGISTRATION' || preview.seatsLeft === 0) {
    const started = preview.status !== 'REGISTRATION';
    return (
      <MoveCard title={started ? 'The draft has already started' : 'This league is full'}>
        <p className="muted">
          {started
            ? 'Teams can only join before the draft, so this league can’t take you this season.'
            : 'Every seat is taken. The commissioner can make room by raising the league size.'}
        </p>
        {!started && (
          <button type="button" className="button" onClick={onStale}>
            Check again
          </button>
        )}
        <Link className="button button--primary" to={paths.newLeague()}>
          Start your own league
        </Link>
      </MoveCard>
    );
  }
  if (!isSignedIn) {
    return (
      <section className="auth-card" aria-label="Sign in to accept the invite">
        <h2 className="lg-title">Create an account to join</h2>
        <p className="muted small auth-card__lead">Already have one? Sign in, and you’ll stay on this invite.</p>
        <SessionNotice />
        <AuthPanel initialMode="signUp" />
      </section>
    );
  }
  return <JoinForm preview={preview} inviteCode={inviteCode} token={token} onStale={onStale} />;
}

function MoveCard({ title, children }) {
  return (
    <section className="auth-card lg-move">
      <h2 className="lg-title">{title}</h2>
      {children}
    </section>
  );
}

function JoinForm({ preview, inviteCode, token, onStale }) {
  const { reload } = useLeagueList();
  const navigate = useNavigate();
  const toast = useToast();
  const [team, setTeam] = useState(() => ({ teamName: '', teamColor: firstFreeColor(preview.teams) }));
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  async function join(event) {
    event.preventDefault();
    const missing = teamErrors(team).teamName;
    if (missing) {
      setError(missing);
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const league = await joinByInvite(inviteCode, { ...team, teamName: team.teamName.trim() }, token);
      // The list is loaded first, so the league home already knows you are in.
      await reload();
      toast.success(`You’re in. Welcome to ${league.name}!`);
      navigate(paths.leagueHome(league.id), { replace: true });
    } catch (err) {
      setError(err.message);
      setBusy(false);
      // Someone may have taken the last seat, or the draft started: show the league as it is now.
      if (err.status === 409) {
        const fresh = await previewInvite(inviteCode, token).catch(() => null);
        if (fresh && (fresh.status !== 'REGISTRATION' || fresh.seatsLeft === 0 || fresh.myStatus === 'ACCEPTED')) onStale();
      }
    }
  }

  return (
    <section className="auth-card" aria-labelledby="join-title">
      <h2 id="join-title" className="lg-title">
        Set up your team
      </h2>
      <form className="lg-form" onSubmit={join} noValidate>
        <TeamFields
          name={team.teamName}
          color={team.teamColor}
          taken={preview.teams.map(({ color }) => color)}
          error={error}
          onChange={(patch) => {
            setTeam((current) => ({ ...current, ...patch }));
            setError(null);
          }}
        />
        <button type="submit" className="button button--primary lg-wide" disabled={busy}>
          {busy ? 'Joining…' : 'Join the league'}
        </button>
      </form>
    </section>
  );
}

export default JoinLeaguePage;
