import { useState } from 'react';
import { updateMyProfile } from '../../services/accountService.js';
import { useToast } from '../toast/useToast.js';

// The name, credentials and bio other players see.
function EditProfileForm({ profile, token, onSaved }) {
  const [form, setForm] = useState({
    displayName: profile.displayName ?? '',
    bio: profile.bio ?? '',
    credentials: profile.credentials ?? '',
  });
  const toast = useToast();
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      onSaved(await updateMyProfile(form, token));
      toast.success('Profile saved.');
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="edit-profile-title">
      <h2 id="edit-profile-title">Edit your profile</h2>
      <form className="stack" onSubmit={submit}>
        <label className="field">
          <span>Display name</span>
          <input
            value={form.displayName}
            maxLength={40}
            autoComplete="name"
            onChange={(e) => setForm({ ...form, displayName: e.target.value })}
          />
        </label>
        <label className="field">
          <span>Credentials</span>
          <input
            value={form.credentials}
            maxLength={300}
            placeholder="e.g. CFA Level II, equity analyst at a regional bank"
            onChange={(e) => setForm({ ...form, credentials: e.target.value })}
          />
        </label>
        <label className="field">
          <span>Bio</span>
          <textarea
            rows={5}
            value={form.bio}
            maxLength={1000}
            placeholder="Your investing style, favourite sectors, anything you want other players to know."
            onChange={(e) => setForm({ ...form, bio: e.target.value })}
          />
          <span className="muted small">{form.bio.length}/1000</span>
        </label>
        {error && (
          <p className="notice notice--error" role="alert">
            {error}
          </p>
        )}
        <button type="submit" className="button button--primary" disabled={busy}>
          {busy ? 'Saving…' : 'Save profile'}
        </button>
      </form>
    </section>
  );
}

export default EditProfileForm;
