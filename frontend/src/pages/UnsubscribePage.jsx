import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import ErrorState from '../components/ui/ErrorState.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import { paths } from '../routes/paths.js';
import { resubscribe, unsubscribe } from '../services/accountService.js';
import '../styles/account.css';

// /unsubscribe?token=…: the link at the foot of every league email. Opening it turns that one kind of
// email off, with no sign-in, and offers to undo it.
function UnsubscribePage() {
  const [params] = useSearchParams();
  const token = params.get('token') ?? '';
  const [result, setResult] = useState(null);
  const [error, setError] = useState(null);
  const [isBusy, setIsBusy] = useState(false);

  // Asking twice does no harm, so a double run in development is fine.
  useEffect(() => {
    let cancelled = false;
    unsubscribe(token)
      .then((next) => {
        if (!cancelled) setResult(next);
      })
      .catch((err) => {
        if (!cancelled) setError(err);
      });
    return () => {
      cancelled = true;
    };
  }, [token]);

  async function change(send) {
    setIsBusy(true);
    setError(null);
    try {
      setResult(await send(token));
    } catch (err) {
      setError(err);
    } finally {
      setIsBusy(false);
    }
  }

  const settings = (
    <Link className="button" to={`${paths.profile()}#notifications`}>
      Choose your emails
    </Link>
  );

  if (error) {
    return (
      <ErrorState
        as="h1"
        title="Your emails were not changed"
        message={error.message}
        onRetry={error.status === 400 ? undefined : () => change(result?.enabled === false ? resubscribe : unsubscribe)}
        action={settings}
      />
    );
  }
  if (!result) return <PageSkeleton label="Turning these emails off…" />;

  return (
    <div className="narrow">
      <section className="auth-card">
        <h1 className="account-title">{result.enabled ? 'These emails are back on' : 'You’re unsubscribed'}</h1>
        <p className="account-lead" role="status">
          {result.enabled
            ? `You’ll get “${result.label}” emails again.`
            : `You won’t get “${result.label}” emails any more. Your other league emails stay as they are.`}
        </p>
        <div className="actions">
          <button type="button" className="button" disabled={isBusy} onClick={() => change(result.enabled ? unsubscribe : resubscribe)}>
            {result.enabled ? 'Turn them off' : 'Undo'}
          </button>
          {settings}
        </div>
      </section>
    </div>
  );
}

export default UnsubscribePage;
