import { useEffect, useState } from 'react';
import { getNotifications, updateNotifications } from '../../services/accountService.js';
import { useToast } from '../toast/useToast.js';
import ErrorState from '../ui/ErrorState.jsx';
import { SkeletonText } from '../ui/Skeleton.jsx';
import '../../styles/account.css';

// One switch for each kind of league email. A switch moves at once and is saved by itself; if saving
// fails it moves back and a toast says so. Emails link here as /profile#notifications.
function NotificationSettings({ token }) {
  const toast = useToast();
  const [preferences, setPreferences] = useState(null);
  const [error, setError] = useState(null);

  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    getNotifications(token)
      .then((result) => {
        if (!cancelled) setPreferences(result?.preferences ?? []);
      })
      .catch((err) => {
        if (!cancelled) setError(err);
      });
    return () => {
      cancelled = true;
    };
  }, [token, attempt]);

  function retry() {
    setError(null);
    setAttempt((n) => n + 1);
  }

  const mark = (changes) =>
    setPreferences((list) => list.map((p) => (p.type in changes ? { ...p, enabled: changes[p.type] } : p)));

  async function change(changes, message) {
    const before = Object.fromEntries(preferences.filter((p) => p.type in changes).map((p) => [p.type, p.enabled]));
    mark(changes);
    try {
      await updateNotifications(changes, token);
      toast.success(message);
    } catch (err) {
      mark(before);
      toast.error(err.message);
    }
  }

  // An older backend has no email choices to show.
  if (error?.status === 404) return null;

  const allOff = preferences?.length > 0 && preferences.every((p) => !p.enabled);
  return (
    <section className="panel" id="notifications" aria-labelledby="notifications-title" tabIndex={-1}>
      <div className="panel__head">
        <h2 id="notifications-title">Email notifications</h2>
        {preferences?.length > 0 && (
          <button
            type="button"
            className="button button--small"
            onClick={() =>
              change(Object.fromEntries(preferences.map((p) => [p.type, allOff])), allOff ? 'All emails are on.' : 'All emails are off.')
            }
          >
            {allOff ? 'Turn all on' : 'Turn all off'}
          </button>
        )}
      </div>
      <p className="muted small">At most one email of each kind a day, or one an hour for trades. Slow drafts email you for every turn. Password resets always arrive.</p>
      {error && <ErrorState title="Could not load your email settings" message={error.message} onRetry={retry} />}
      {!error && !preferences && <SkeletonText lines={5} />}
      {!error && preferences && (
        <ul className="switches">
          {preferences.map(({ type, label, description, enabled }) => (
            <li key={type}>
              <label className="switch">
                <span>
                  <span className="switch__label">{label}</span>
                  <span className="muted small" id={`notify-${type}`}>
                    {description}
                  </span>
                </span>
                <input
                  type="checkbox"
                  role="switch"
                  checked={enabled}
                  aria-label={label}
                  aria-describedby={`notify-${type}`}
                  onChange={() => change({ [type]: !enabled }, `“${label}” emails are ${enabled ? 'off' : 'on'}.`)}
                />
              </label>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

export default NotificationSettings;
