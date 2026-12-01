import { useState } from 'react';
import { resetPassword } from '../../services/accountService.js';

// Opened from the emailed link (?reset=<token>): choose a new password.
function ResetPasswordForm({ resetToken, onDone }) {
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [error, setError] = useState('');
  const [done, setDone] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);

  async function handleSubmit(e) {
    e.preventDefault();
    if (password.length < 8) {
      setError('Password must be at least 8 characters.');
      return;
    }
    if (password !== confirm) {
      setError('The passwords do not match.');
      return;
    }
    setError('');
    setIsSubmitting(true);
    try {
      await resetPassword(resetToken, password);
      setDone(true);
    } catch (err) {
      setError(err?.message || 'Could not reset the password. Please try again.');
    } finally {
      setIsSubmitting(false);
    }
  }

  if (done) {
    return (
      <section className="panel" aria-label="Password reset">
        <p role="status">Your password has been changed. Sign in with the new one.</p>
        <button type="button" onClick={onDone}>Go to sign in</button>
      </section>
    );
  }

  return (
    <section className="panel" aria-label="Choose a new password">
      <h2>Choose a new password</h2>
      <form onSubmit={handleSubmit} aria-label="Set a new password" className="stack">
        <label>
          New password
          <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="new-password" />
        </label>
        <label>
          Confirm new password
          <input type="password" value={confirm} onChange={(e) => setConfirm(e.target.value)} autoComplete="new-password" />
        </label>
        {error && <p role="alert" className="error">{error}</p>}
        <button type="submit" disabled={isSubmitting}>
          {isSubmitting ? 'Saving…' : 'Set new password'}
        </button>
      </form>
    </section>
  );
}

export default ResetPasswordForm;
