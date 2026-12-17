import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { useAuth } from '../auth/useAuth.js';
import { useToast } from '../components/toast/useToast.js';
import { paths } from '../routes/paths.js';
import { changePassword, getMyProfile, getPlayer, updateMyProfile } from '../services/accountService.js';
import { formatDateTime } from '../utils/format.js';

const STATUS_LABELS = {
  REGISTRATION: 'sign-ups open',
  DRAFTING: 'drafting',
  PRESEASON: 'draft complete',
  IN_SEASON: 'in season',
  COMPLETE: 'complete',
};

// Your own profile (editable, with a password change) or another player's (read only).
// userId null means your own.
function ProfilePage({ userId = null, token, onUnauthorized, onBack }) {
  const own = userId == null;
  const [profile, setProfile] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => {
    let cancelled = false;
    (own ? getMyProfile(token) : getPlayer(userId, token))
      .then((next) => {
        if (!cancelled) setProfile(next);
      })
      .catch((err) => {
        if (err.status === 401) onUnauthorized?.();
        if (!cancelled) setError(err.message);
      });
    return () => {
      cancelled = true;
    };
  }, [own, userId, token, onUnauthorized]);

  if (error) return <p role="alert" className="notice notice--error">Could not load the profile: {error}</p>;
  if (!profile) return <p className="loading">Loading the profile…</p>;

  return (
    <div className="profile">
      {!own && onBack && (
        <button type="button" className="text-link" onClick={onBack}>
          ← Back
        </button>
      )}
      <section className="hero">
        <div>
          <p className="eyebrow">{own ? 'Your profile' : 'Player profile'}</p>
          <h1>{profile.publicName}</h1>
          {profile.credentials && <p className="credentials">{profile.credentials}</p>}
          {own && <p className="muted small">Signed in as {profile.email}. Other players never see your email.</p>}
        </div>
        <div className="hero__stats">
          <div className="stat">
            <span className="stat__label">Leagues won</span>
            <span className="stat__value">
              <span aria-hidden="true">🏆</span> {profile.trophyCount}
            </span>
          </div>
        </div>
      </section>

      <div className="admin-grid">
        <section className="panel">
          <h2>About</h2>
          {profile.bio ? <p className="bio">{profile.bio}</p> : <p className="muted">{own ? 'You have not written a bio yet.' : 'No bio yet.'}</p>}
          <h3>Trophies</h3>
          {profile.trophies.length === 0 ? (
            <p className="muted">No leagues won yet.</p>
          ) : (
            <ul className="list">
              {profile.trophies.map((t) => (
                <li key={t.leagueId}>
                  <span aria-hidden="true">🏆</span>
                  <span className="grow">
                    <Link className="text-link strong" to={paths.standings(t.leagueId)}>
                      {t.leagueName}
                    </Link>{' '}
                    with {t.teamName}
                  </span>
                  <span className="muted small">
                    {t.points >= 0 ? '+' : ''}
                    {Number(t.points).toFixed(1)} pts · {t.seasonMonths} mo · {formatDateTime(t.awardedAt)}
                  </span>
                </li>
              ))}
            </ul>
          )}
          <h3>Leagues</h3>
          {profile.leagues.length === 0 ? (
            <p className="muted">Not in a league yet.</p>
          ) : (
            <ul className="list">
              {profile.leagues.map((m) => (
                <li key={m.leagueId}>
                  <span className="grow">
                    <Link className="text-link strong" to={paths.leagueHome(m.leagueId)}>
                      {m.leagueName}
                    </Link>{' '}
                    · {m.teamName}
                  </span>
                  <span className="muted small">
                    {STATUS_LABELS[m.leagueStatus] ?? m.leagueStatus}
                    {own && m.teamStatus !== 'ACCEPTED' && ` · request ${m.teamStatus.toLowerCase()}`}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </section>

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

function EditProfileForm({ profile, token, onSaved }) {
  const [form, setForm] = useState({
    displayName: profile.displayName ?? '',
    bio: profile.bio ?? '',
    credentials: profile.credentials ?? '',
  });
  const toast = useToast();
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      onSaved(await updateMyProfile(form, token));
      toast.success('Profile saved.');
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="edit-profile-title">
      <h2 id="edit-profile-title">Edit your profile</h2>
      <form className="stack" onSubmit={submit}>
        <label className="field">
          <span>Display name</span>
          <input value={form.displayName} maxLength={40} onChange={(e) => setForm({ ...form, displayName: e.target.value })} />
        </label>
        <label className="field">
          <span>Credentials</span>
          <input
            value={form.credentials}
            maxLength={300}
            placeholder="e.g. CFA Level II, equity analyst at a regional bank"
            onChange={(e) => setForm({ ...form, credentials: e.target.value })}
          />
        </label>
        <label className="field">
          <span>Bio</span>
          <textarea
            rows={5}
            value={form.bio}
            maxLength={1000}
            placeholder="Your investing style, favourite sectors, anything you want other players to know."
            onChange={(e) => setForm({ ...form, bio: e.target.value })}
          />
          <span className="muted small">{form.bio.length}/1000</span>
        </label>
        {error && <p className="notice notice--error" role="alert">{error}</p>}
        <button type="submit" className="button button--primary" disabled={busy}>Save profile</button>
      </form>
    </section>
  );
}

function ChangePasswordForm({ token }) {
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [confirm, setConfirm] = useState('');
  const toast = useToast();
  const { updateSession } = useAuth();
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    if (next !== confirm) {
      setError('The new passwords do not match.');
      return;
    }
    setBusy(true);
    setError(null);
    try {
      // The change signs out every other session; this one gets a fresh token to stay signed in
      // (an older backend sends none, and the current token keeps working).
      updateSession(await changePassword(current, next, token));
      setCurrent('');
      setNext('');
      setConfirm('');
      toast.success('Password changed.');
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="password-title">
      <h2 id="password-title">Change password</h2>
      <form className="stack" onSubmit={submit}>
        <label className="field">
          <span>Current password</span>
          <input type="password" autoComplete="current-password" value={current} onChange={(e) => setCurrent(e.target.value)} />
        </label>
        <label className="field">
          <span>New password (at least 8 characters)</span>
          <input type="password" autoComplete="new-password" value={next} onChange={(e) => setNext(e.target.value)} />
        </label>
        <label className="field">
          <span>Confirm new password</span>
          <input type="password" autoComplete="new-password" value={confirm} onChange={(e) => setConfirm(e.target.value)} />
        </label>
        {error && <p className="notice notice--error" role="alert">{error}</p>}
        <button type="submit" className="button" disabled={busy || !current || !next}>Change password</button>
      </form>
    </section>
  );
}

export default ProfilePage;
