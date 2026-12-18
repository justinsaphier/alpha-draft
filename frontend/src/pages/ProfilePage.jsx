import { useCallback, useEffect, useState } from 'react';
import { Link, useLocation } from 'react-router';
import Icon from '../components/layout/Icon.jsx';
import Avatar from '../components/profile/Avatar.jsx';
import CareerStats from '../components/profile/CareerStats.jsx';
import ChangePasswordForm from '../components/profile/ChangePasswordForm.jsx';
import EditProfileForm from '../components/profile/EditProfileForm.jsx';
import NotificationSettings from '../components/profile/NotificationSettings.jsx';
import ErrorState from '../components/ui/ErrorState.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import { leagueStatusLabel } from '../leagues/status.js';
import { paths } from '../routes/paths.js';
import { getMyProfile, getPlayer } from '../services/accountService.js';
import { formatTradeDate } from '../utils/format.js';
import { fmtPts } from '../utils/points.js';
import '../styles/account.css';

// Your own profile (editable, with email settings and a password change) or another player's (read
// only). userId null means your own.
function ProfilePage({ userId = null, token, onUnauthorized, onBack }) {
  const own = userId == null;
  const { hash } = useLocation();
  const [profile, setProfile] = useState(null);
  const [error, setError] = useState(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    (own ? getMyProfile(token) : getPlayer(userId, token))
      .then((next) => {
        if (cancelled) return;
        setProfile(next);
        setError(null);
      })
      .catch((err) => {
        if (err.status === 401) onUnauthorized?.();
        if (!cancelled) setError(err);
      });
    return () => {
      cancelled = true;
    };
  }, [own, userId, token, onUnauthorized, attempt]);

  // Emails link to /profile#notifications, which only exists once the profile has loaded.
  const isLoaded = profile !== null;
  useEffect(() => {
    if (isLoaded && hash === '#notifications') {
      document.getElementById('notifications')?.scrollIntoView?.();
    }
  }, [isLoaded, hash]);

  const retry = useCallback(() => {
    setError(null);
    setAttempt((n) => n + 1);
  }, []);

  if (error && !profile) {
    return error.status === 404 ? (
      <ErrorState as="h1" title="We couldn’t find that player" message={error.message} action={<Link className="button" to={paths.trophies()}>Open the trophy room</Link>} />
    ) : (
      <ErrorState as="h1" title="Could not load the profile" message={error.message} onRetry={retry} />
    );
  }
  if (!profile) return <PageSkeleton label="Loading the profile…" />;

  return (
    <div className="profile">
      {!own && onBack && (
        <div>
          <button type="button" className="text-link" onClick={onBack}>
            ← Back
          </button>
        </div>
      )}
      <section className="profile-head">
        <Avatar name={profile.publicName} color={profile.avatarColor} large />
        <div>
          <p className="eyebrow">{own ? 'Your profile' : 'Player profile'}</p>
          <h1>{profile.publicName}</h1>
          {profile.credentials && <p className="credentials">{profile.credentials}</p>}
          {own && <p className="muted small">Signed in as {profile.email}. Other players never see your email.</p>}
        </div>
      </section>

      <CareerStats career={profile.career} />

      <div className={own ? 'admin-grid' : 'stack'}>
        <div className="stack">
          <section className="panel" aria-labelledby="about-title">
            <h2 id="about-title">About</h2>
            {profile.bio ? (
              <p className="bio">{profile.bio}</p>
            ) : (
              <p className="muted">{own ? 'Nothing here yet. Tell the league how you invest.' : 'No bio yet.'}</p>
            )}
          </section>
          <section className="panel" aria-labelledby="trophies-title">
            <h2 id="trophies-title">Trophies</h2>
            <TrophyShelf trophies={profile.trophies} own={own} />
          </section>
          <section className="panel" aria-labelledby="leagues-title">
            <h2 id="leagues-title">Leagues</h2>
            <Memberships leagues={profile.leagues} own={own} />
          </section>
          {own && <NotificationSettings token={token} />}
        </div>

        {own && (
          <div className="stack">
            <EditProfileForm profile={profile} token={token} onSaved={setProfile} />
            <ChangePasswordForm token={token} />
          </div>
        )}
      </div>
    </div>
  );
}

// teamId is null when the league has since been deleted: the trophy stays, without links. (It is missing
// altogether from an older backend, which still has the league.)
function TrophyShelf({ trophies, own }) {
  if (trophies.length === 0) {
    return <p className="muted">{own ? 'Win a league and its trophy appears here.' : 'No leagues won yet.'}</p>;
  }
  return (
    <ul className="trophy-shelf">
      {trophies.map((t) => (
        <li key={t.leagueId}>
          <Icon name="trophy" size={28} />
          <div>
            <p>
              {t.teamId === null ? (
                <span className="strong">{t.leagueName}</span>
              ) : (
                <Link className="text-link strong" to={paths.standings(t.leagueId)}>
                  {t.leagueName}
                </Link>
              )}
            </p>
            <p className="small">
              {t.teamId == null ? t.teamName : <Link className="text-link" to={paths.team(t.leagueId, t.teamId)}>{t.teamName}</Link>}{' '}
              <span className="mono">{fmtPts(t.points)}</span>
            </p>
            <p className="muted small">
              {t.seasonMonths}-month season · {formatTradeDate(String(t.awardedAt).slice(0, 10))}
            </p>
          </div>
        </li>
      ))}
    </ul>
  );
}

const REQUEST_LABELS = { PENDING: 'request pending', REJECTED: 'request turned down' };

function Memberships({ leagues, own }) {
  if (leagues.length === 0) {
    return own ? (
      <>
        <p className="muted">You’re not in a league yet. Join one, or start your own and invite friends.</p>
        <div className="actions">
          <Link className="button button--primary" to={paths.leagues()}>
            Find a league
          </Link>
          <Link className="button" to={paths.newLeague()}>
            Start a league
          </Link>
        </div>
      </>
    ) : (
      <p className="muted">Not in a league yet.</p>
    );
  }
  return (
    <ul className="list">
      {leagues.map((m) => (
        <li key={m.leagueId}>
          <span className="grow">
            <Link className="text-link strong" to={paths.leagueHome(m.leagueId)}>
              {m.leagueName}
            </Link>{' '}
            ·{' '}
            {m.teamId != null && m.teamStatus === 'ACCEPTED' ? (
              <Link className="text-link" to={paths.team(m.leagueId, m.teamId)}>
                {m.teamName}
              </Link>
            ) : (
              m.teamName
            )}
          </span>
          <span className="muted small">
            {m.rank != null && `#${m.rank} of ${m.teams} · `}
            {leagueStatusLabel(m.leagueStatus)}
            {own && m.teamStatus !== 'ACCEPTED' && ` · ${REQUEST_LABELS[m.teamStatus] ?? m.teamStatus.toLowerCase()}`}
          </span>
        </li>
      ))}
    </ul>
  );
}

export default ProfilePage;
