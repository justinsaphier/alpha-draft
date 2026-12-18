import { useState } from 'react';
import { useAuth } from '../../auth/useAuth.js';
import { changePassword } from '../../services/accountService.js';
import { MIN_PASSWORD_LENGTH, TOO_SHORT } from '../../utils/password.js';
import PasswordField from '../auth/PasswordField.jsx';
import { useToast } from '../toast/useToast.js';

const EMPTY = { current: '', next: '', confirm: '' };

function ChangePasswordForm({ token }) {
  const [form, setForm] = useState(EMPTY);
  const toast = useToast();
  const { updateSession } = useAuth();
  const [errors, setErrors] = useState({});
  const [busy, setBusy] = useState(false);

  const set = (field) => (value) => {
    setForm((now) => ({ ...now, [field]: value }));
    setErrors({});
  };

  async function submit(event) {
    event.preventDefault();
    const found = {
      current: form.current ? undefined : 'Enter your current password.',
      next: form.next.length < MIN_PASSWORD_LENGTH ? TOO_SHORT : undefined,
      confirm: form.next === form.confirm ? undefined : 'The new passwords do not match.',
    };
    setErrors(found);
    if (found.current || found.next || found.confirm) return;
    setBusy(true);
    try {
      // The change signs out every other session; this one gets a fresh token to stay signed in
      // (an older backend sends none, and the current token keeps working).
      updateSession(await changePassword(form.current, form.next, token));
      setForm(EMPTY);
      toast.success('Password changed. Your other devices are signed out.');
    } catch (err) {
      const fields = err.fieldErrors ?? {};
      const known = fields.currentPassword || fields.password;
      setErrors({ current: fields.currentPassword, next: fields.password, form: known ? undefined : err.message });
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="password-title">
      <h2 id="password-title">Change password</h2>
      <form className="account-form" onSubmit={submit} aria-labelledby="password-title" noValidate>
        <PasswordField label="Current password" value={form.current} onChange={set('current')} error={errors.current} />
        <PasswordField label="New password" value={form.next} onChange={set('next')} error={errors.next} isNew />
        <PasswordField label="Confirm new password" value={form.confirm} onChange={set('confirm')} error={errors.confirm} isConfirm />
        {errors.form && (
          <p className="notice notice--error" role="alert">
            {errors.form}
          </p>
        )}
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Saving…' : 'Change password'}
        </button>
      </form>
    </section>
  );
}

export default ChangePasswordForm;
