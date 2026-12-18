import { useState } from 'react';
import { useAuth } from '../../auth/useAuth.js';
import PasswordField from './PasswordField.jsx';
import TextField from './TextField.jsx';

// Shows the backend's message, or the first field error the backend sent.
function errorMessage(err) {
  const fieldMessage = Object.values(err?.fieldErrors ?? {})[0];
  return fieldMessage || err?.message || 'Could not sign in. Please try again.';
}

// email/onEmail are optional, to keep the typed email when switching between forms.
function SignInForm({ onForgotPassword, email: sharedEmail, onEmail }) {
  const { signIn } = useAuth();
  const [ownEmail, setOwnEmail] = useState('');
  const email = sharedEmail ?? ownEmail;
  const setEmail = onEmail ?? setOwnEmail;
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);

  async function handleSubmit(e) {
    e.preventDefault();
    if (!email.trim() || !password) {
      setError('Enter your email and password.');
      return;
    }

    setError('');
    setIsSubmitting(true);
    try {
      await signIn({ email: email.trim(), password });
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <form onSubmit={handleSubmit} aria-label="Sign in" className="account-form" noValidate>
      <TextField label="Email" type="email" value={email} onChange={setEmail} autoComplete="email" />
      <PasswordField label="Password" value={password} onChange={setPassword} />
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
      <button type="submit" className="button button--primary" disabled={isSubmitting}>
        {isSubmitting ? 'Signing in…' : 'Sign in'}
      </button>
      {onForgotPassword && (
        <button type="button" className="text-link" onClick={onForgotPassword}>
          Forgot password?
        </button>
      )}
    </form>
  );
}

export default SignInForm;
