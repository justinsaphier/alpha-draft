import { useEffect, useRef, useState } from 'react';
import { requestPasswordReset } from '../../services/accountService.js';
import { looksLikeEmail } from '../../utils/password.js';
import TextField from './TextField.jsx';

const RESEND_AFTER_S = 60;
// The backend sends at most three links an hour to one address, so stop offering more.
const MAX_LINKS = 3;

// Asks for a reset link, then says to check the inbox. The answer is the same whether or not the email
// has an account, so this form cannot be used to find out who plays.
function ForgotPasswordForm({ onBack, email: sharedEmail, onEmail }) {
  const [ownEmail, setOwnEmail] = useState('');
  const email = sharedEmail ?? ownEmail;
  const setEmail = onEmail ?? setOwnEmail;
  const [sentCount, setSentCount] = useState(0);
  const [isSent, setIsSent] = useState(false);
  const [wait, setWait] = useState(0);
  const [error, setError] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);
  const sentHeading = useRef(null);

  // Counts the seconds until another link may be asked for.
  useEffect(() => {
    if (wait <= 0) return undefined;
    const timer = setTimeout(() => setWait(wait - 1), 1000);
    return () => clearTimeout(timer);
  }, [wait]);

  // The form is gone once the link is sent, so move focus to what replaced it.
  useEffect(() => {
    if (isSent) sentHeading.current?.focus();
  }, [isSent]);

  async function send() {
    setError('');
    setIsSubmitting(true);
    try {
      await requestPasswordReset(email.trim());
      setIsSent(true);
      setSentCount((count) => count + 1);
      setWait(RESEND_AFTER_S);
    } catch (err) {
      setError(err?.message || 'Could not send the reset link. Please try again.');
    } finally {
      setIsSubmitting(false);
    }
  }

  function handleSubmit(e) {
    e.preventDefault();
    if (!email.trim()) {
      setError('Enter the email you signed up with.');
      return;
    }
    if (!looksLikeEmail(email)) {
      setError('That email looks incomplete.');
      return;
    }
    send();
  }

  if (isSent) {
    return (
      <div className="account-form">
        <div role="status">
          <h3 className="account-form__title" ref={sentHeading} tabIndex={-1}>
            Check your email
          </h3>
          <p>
            If <strong>{email.trim()}</strong> has an account, a reset link is on its way. It works once, for one hour.
          </p>
        </div>
        <p className="muted small">
          Not there after a minute or two? Look in spam or promotions, and check that this is the address you signed up
          with.
        </p>
        {error && (
          <p role="alert" className="error">
            {error}
          </p>
        )}
        {sentCount < MAX_LINKS ? (
          <button type="button" className="button" onClick={send} disabled={isSubmitting || wait > 0}>
            {isSubmitting ? 'Sending…' : wait > 0 ? `Resend in ${wait} s` : 'Resend the link'}
          </button>
        ) : (
          <p className="muted small">You have asked for {MAX_LINKS} links, the most we send in an hour.</p>
        )}
        <button type="button" className="text-link" onClick={() => setIsSent(false)}>
          Use a different email
        </button>
        {onBack && (
          <button type="button" className="text-link" onClick={onBack}>
            Back to sign in
          </button>
        )}
      </div>
    );
  }

  return (
    <form onSubmit={handleSubmit} aria-label="Reset password" className="account-form" noValidate>
      <p className="muted small">Enter the email you signed up with and we’ll send you a link to choose a new password.</p>
      <TextField
        label="Email"
        type="email"
        value={email}
        onChange={(value) => {
          setEmail(value);
          setError('');
        }}
        autoComplete="email"
        error={error}
      />
      <button type="submit" className="button button--primary" disabled={isSubmitting}>
        {isSubmitting ? 'Sending…' : 'Email me a reset link'}
      </button>
      {onBack && (
        <button type="button" className="text-link" onClick={onBack}>
          Back to sign in
        </button>
      )}
    </form>
  );
}

export default ForgotPasswordForm;
