import { LogOut } from 'lucide-react';
import { useState } from 'react';
import { useAuth } from '../../auth/AuthContext.jsx';
import ForgotPasswordForm from './ForgotPasswordForm.jsx';
import SignInForm from './SignInForm.jsx';
import SignUpForm from './SignUpForm.jsx';

// Shows the sign-in, sign-up or forgotten-password form when signed out, and the account status
// (with a link to the profile) when signed in.
function AuthPanel({ onOpenProfile }) {
  const { isSignedIn, user, signOut } = useAuth();
  const [mode, setMode] = useState('signIn');

  if (isSignedIn) {
    return (
      <section aria-label="Account" className="account">
        <span className="account__avatar" aria-hidden="true">
          {user.email.charAt(0).toUpperCase()}
        </span>
        <p className="account__who">
          <span className="sr-only">Signed in as </span>
          {onOpenProfile ? (
            <button type="button" className="text-link" onClick={onOpenProfile}>
              <strong>{user.email}</strong>
            </button>
          ) : (
            <strong>{user.email}</strong>
          )}
          <span className={`role-chip role-chip--${user.role.toLowerCase()}`}>{user.role}</span>
        </p>
        <button type="button" className="button button--quiet button--small" onClick={signOut}>
          <LogOut size={14} aria-hidden="true" />
          Sign out
        </button>
      </section>
    );
  }

  return (
    <section aria-label="Account" className="auth-panel">
      <div role="group" aria-label="Account action" className="auth-switch">
        <button type="button" aria-pressed={mode === 'signIn'} onClick={() => setMode('signIn')}>
          Sign in
        </button>
        <button type="button" aria-pressed={mode === 'signUp'} onClick={() => setMode('signUp')}>
          Create account
        </button>
      </div>
      {mode === 'signIn' && <SignInForm onForgotPassword={() => setMode('forgot')} />}
      {mode === 'signUp' && <SignUpForm />}
      {mode === 'forgot' && <ForgotPasswordForm onBack={() => setMode('signIn')} />}
    </section>
  );
}

export default AuthPanel;
