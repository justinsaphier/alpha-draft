import { useState } from 'react';
import { useAuth } from '../../auth/useAuth.js';
import '../../styles/account.css';
import ForgotPasswordForm from './ForgotPasswordForm.jsx';
import IntentPicker from './IntentPicker.jsx';
import SignInForm from './SignInForm.jsx';
import SignUpForm from './SignUpForm.jsx';

// Shows the sign-in, sign-up or forgotten-password form when signed out, and the account status
// when signed in. initialMode picks the first form: 'signIn' (default) or 'signUp' (an invite link,
// where most visitors are new). initialIntent ('join' or 'start') makes sign-up ask whether the player
// wants to join or start a league, and take them there; leave it out where the page itself decides.
function AuthPanel({ initialMode = 'signIn', initialIntent = null }) {
  const { isSignedIn, user, signOut } = useAuth();
  const [mode, setMode] = useState(initialMode);
  const [intent, setIntent] = useState(initialIntent);
  // Shared by the three forms, so switching between them keeps what was typed.
  const [email, setEmail] = useState('');

  if (isSignedIn) {
    return (
      <section aria-label="Account" className="account">
        <span className="account__avatar" aria-hidden="true">
          {user.email.charAt(0).toUpperCase()}
        </span>
        <p className="account__who">
          <span className="sr-only">Signed in as </span>
          <strong>{user.email}</strong>
          <span className={`role-chip role-chip--${user.role.toLowerCase()}`}>{user.role}</span>
        </p>
        <button type="button" className="button button--quiet button--small" onClick={signOut}>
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
      {mode === 'signIn' && <SignInForm email={email} onEmail={setEmail} onForgotPassword={() => setMode('forgot')} />}
      {mode === 'signUp' && (
        <>
          {intent && <IntentPicker value={intent} onChange={setIntent} />}
          <SignUpForm intent={intent} email={email} onEmail={setEmail} onUseExisting={() => setMode('signIn')} />
        </>
      )}
      {mode === 'forgot' && <ForgotPasswordForm email={email} onEmail={setEmail} onBack={() => setMode('signIn')} />}
    </section>
  );
}

export default AuthPanel;
