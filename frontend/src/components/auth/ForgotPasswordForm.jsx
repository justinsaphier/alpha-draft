import { useState } from 'react';
import { requestPasswordReset } from '../../services/accountService.js';

// Asks for a reset link. The answer is the same whether or not the email has an account.
function ForgotPasswordForm({ onBack }) {
  const [email, setEmail] = useState('');
  const [sent, setSent] = useState(null);
  const [error, setError] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);

  async function handleSubmit(e) {
    e.preventDefault();
    if (!email.trim()) {
      setError('Enter the email you signed up with.');
      return;
    }
    setError('');
    setIsSubmitting(true);
    try {
      const result = await requestPasswordReset(email.trim());
      setSent(result?.message ?? 'If that email has an account, a reset link is on its way.');
    } catch (err) {
      setError(err?.message || 'Could not send the reset link. Please try again.');
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <form onSubmit={handleSubmit} aria-label="Reset password">
      {sent ? (
        <p role="status">{sent}</p>
      ) : (
        <>
          <label>
            Email
            <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="email" />
          </label>
          {error && <p role="alert" className="error">{error}</p>}
          <button type="submit" disabled={isSubmitting}>
            {isSubmitting ? 'Sending…' : 'Email me a reset link'}
          </button>
        </>
      )}
      <button type="button" className="text-link" onClick={onBack}>
        Back to sign in
      </button>
    </form>
  );
}

export default ForgotPasswordForm;
