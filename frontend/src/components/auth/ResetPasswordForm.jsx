import { useEffect, useRef, useState } from 'react';
import { checkResetLink, resetPassword } from '../../services/accountService.js';
import { MIN_PASSWORD_LENGTH, TOO_SHORT } from '../../utils/password.js';
import PasswordField from './PasswordField.jsx';

// Opened from the emailed link: choose a new password. The link is checked in the background, so an old
// one says so before anything is typed; if the check itself fails, the form still works.
//   onDone(session)  the password is set; session is null from an older backend that does not sign in
//   onBadLink()      the link was used, has run out, or is not complete
function ResetPasswordForm({ resetToken, onDone, onBadLink }) {
  const [account, setAccount] = useState(null);
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [errors, setErrors] = useState({});
  const [isSubmitting, setIsSubmitting] = useState(false);
  const passwordRef = useRef(null);
  const confirmRef = useRef(null);
  const badLink = useRef(onBadLink);
  useEffect(() => {
    badLink.current = onBadLink;
  }, [onBadLink]);

  useEffect(() => {
    let cancelled = false;
    checkResetLink(resetToken)
      .then((result) => {
        if (!cancelled) setAccount(result?.email ?? null);
      })
      .catch((err) => {
        if (!cancelled && err?.status === 400) badLink.current?.();
      });
    return () => {
      cancelled = true;
    };
  }, [resetToken]);

  async function handleSubmit(e) {
    e.preventDefault();
    if (password.length < MIN_PASSWORD_LENGTH) {
      setErrors({ password: TOO_SHORT });
      passwordRef.current?.focus();
      return;
    }
    if (password !== confirm) {
      setErrors({ confirm: 'The passwords do not match.' });
      confirmRef.current?.focus();
      return;
    }
    setErrors({});
    setIsSubmitting(true);
    try {
      const session = await resetPassword(resetToken, password);
      onDone(session);
    } catch (err) {
      if (err?.fieldErrors?.password) {
        setErrors({ password: err.fieldErrors.password });
      } else if (err?.status === 400) {
        badLink.current?.();
      } else {
        setErrors({ form: err?.message || 'Could not reset the password. Please try again.' });
      }
      setIsSubmitting(false);
    }
  }

  return (
    <form onSubmit={handleSubmit} aria-label="Set a new password" className="account-form" noValidate>
      <p className="muted small">{account ? `For ${account}. ` : ''}Your other devices will be signed out.</p>
      {/* Tells a password manager which account the new password belongs to. */}
      <input type="text" className="sr-only" aria-hidden="true" tabIndex={-1} autoComplete="username" value={account ?? ''} readOnly />
      <PasswordField
        label="New password"
        value={password}
        onChange={(value) => {
          setPassword(value);
          setErrors({});
        }}
        isNew
        inputRef={passwordRef}
        error={errors.password}
      />
      <PasswordField
        label="Confirm new password"
        value={confirm}
        onChange={(value) => {
          setConfirm(value);
          setErrors({});
        }}
        isConfirm
        inputRef={confirmRef}
        error={errors.confirm}
      />
      {errors.form && (
        <p role="alert" className="error">
          {errors.form}
        </p>
      )}
      <button type="submit" className="button button--primary" disabled={isSubmitting}>
        {isSubmitting ? 'Saving…' : 'Set new password'}
      </button>
    </form>
  );
}

export default ResetPasswordForm;
