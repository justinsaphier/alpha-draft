import { useRef, useState } from 'react';
import { Link } from 'react-router';
import { useAuth } from '../../auth/useAuth.js';
import { paths } from '../../routes/paths.js';
import { clearReturnTo, peekReturnTo, rememberReturnTo } from '../../routes/returnTo.js';
import { MIN_PASSWORD_LENGTH, TOO_SHORT, looksLikeEmail } from '../../utils/password.js';
import PasswordField from './PasswordField.jsx';
import TextField from './TextField.jsx';

const MAX_NAME_LENGTH = 40;
const TAKEN = /already exists/i;

// Creates an account.
//   intent           'join' or 'start' decides where the new player lands: the league list (or the page or
//                    invite they came for), or the create-a-league page. Leave it out on a page that takes
//                    over by itself after sign-up, such as an invite.
//   email/onEmail    optional, to keep the typed email when switching between forms
//   onUseExisting    optional, offered when the email already has an account
function SignUpForm({ intent, email: sharedEmail, onEmail, onUseExisting }) {
  const { signUp } = useAuth();
  const [ownEmail, setOwnEmail] = useState('');
  const email = sharedEmail ?? ownEmail;
  const setEmail = onEmail ?? setOwnEmail;
  const [name, setName] = useState('');
  const [password, setPassword] = useState('');
  const [errors, setErrors] = useState({});
  const [isSubmitting, setIsSubmitting] = useState(false);
  const emailRef = useRef(null);
  const passwordRef = useRef(null);

  const change = (field, setValue) => (value) => {
    setValue(value);
    setErrors((current) => ({ ...current, [field]: undefined, form: undefined }));
  };

  // Once a field has been left, say what is wrong with it; an untouched empty field says nothing yet.
  function checkEmail() {
    if (email.trim() && !looksLikeEmail(email)) {
      setErrors((current) => ({ ...current, email: 'That email looks incomplete.' }));
    }
  }

  async function handleSubmit(e) {
    e.preventDefault();
    const found = {
      email: !email.trim() ? 'Enter an email address.' : looksLikeEmail(email) ? undefined : 'That email looks incomplete.',
      password: password.length < MIN_PASSWORD_LENGTH ? TOO_SHORT : undefined,
    };
    setErrors(found);
    if (found.email || found.password) {
      (found.email ? emailRef : passwordRef).current?.focus();
      return;
    }

    // Signing in takes the player to the remembered page at once, so it is set before the request.
    const before = peekReturnTo();
    if (intent === 'start') {
      rememberReturnTo(paths.newLeague());
    } else if (intent === 'join' && !before) {
      rememberReturnTo(paths.leagues());
    }
    setIsSubmitting(true);
    try {
      const details = { email: email.trim(), password };
      await signUp(name.trim() ? { ...details, displayName: name.trim() } : details);
    } catch (err) {
      if (before) rememberReturnTo(before);
      else if (intent) clearReturnTo();
      const fields = err?.fieldErrors ?? {};
      const known = fields.email || fields.password || fields.displayName;
      setErrors({ ...fields, form: known ? undefined : err?.message || 'Could not create your account. Please try again.' });
      if (fields.email) emailRef.current?.focus();
      setIsSubmitting(false);
      return;
    }
    setIsSubmitting(false);
  }

  return (
    <form onSubmit={handleSubmit} aria-label="Create account" className="account-form" noValidate>
      <TextField
        label="Email"
        type="email"
        value={email}
        onChange={change('email', setEmail)}
        onBlur={checkEmail}
        autoComplete="email"
        inputRef={emailRef}
        error={errors.email}
      />
      {TAKEN.test(errors.email ?? '') && onUseExisting && (
        <button type="button" className="text-link" onClick={onUseExisting}>
          Use this email to sign in instead
        </button>
      )}
      <TextField
        label="Your name (optional)"
        value={name}
        onChange={change('displayName', setName)}
        maxLength={MAX_NAME_LENGTH}
        autoComplete="name"
        hint="What other players see. You can change it later."
        error={errors.displayName}
      />
      <PasswordField label="Password" value={password} onChange={change('password', setPassword)} isNew inputRef={passwordRef} error={errors.password} />
      {errors.form && (
        <p role="alert" className="error">
          {errors.form}
        </p>
      )}
      <button type="submit" className="button button--primary" disabled={isSubmitting}>
        {isSubmitting ? 'Creating account…' : intent === 'start' ? 'Create account and start a league' : 'Create account'}
      </button>
      <p className="muted small account-form__note">
        New here?{' '}
        <Link className="text-link" to={paths.howToPlay()}>
          See how the game works
        </Link>
      </p>
    </form>
  );
}

export default SignUpForm;
