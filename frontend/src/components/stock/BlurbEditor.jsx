import { useId, useState } from 'react';
import { restoreBlurb, saveBlurb } from '../../services/stockResearchService.js';
import { useToast } from '../toast/useToast.js';

const MAX_LENGTH = 600;

// For admins: rewrite what the company does, or go back to the Wikipedia text.
function BlurbEditor({ ticker, profile, token, onSaved }) {
  const [text, setText] = useState(null);
  const [error, setError] = useState(null);
  const [isBusy, setIsBusy] = useState(false);
  const id = useId();
  const toast = useToast();

  async function run(action, done) {
    setIsBusy(true);
    setError(null);
    try {
      await action();
      setText(null);
      toast.success(done);
      onSaved();
    } catch (err) {
      setError(err.message);
    } finally {
      setIsBusy(false);
    }
  }

  if (text === null) {
    return (
      <div className="actions">
        <button type="button" className="button button--small button--quiet" onClick={() => setText(profile.blurb ?? '')}>
          Edit description
        </button>
      </div>
    );
  }
  return (
    <form
      className="blurb-editor"
      onSubmit={(event) => {
        event.preventDefault();
        run(() => saveBlurb(ticker, text, token), 'Description saved.');
      }}
    >
      <div className="field">
        <label htmlFor={id}>What {ticker} does</label>
        <textarea
          id={id}
          rows={4}
          maxLength={MAX_LENGTH}
          value={text}
          onChange={(event) => setText(event.target.value)}
          aria-invalid={Boolean(error)}
          aria-describedby={error ? `${id}-error` : undefined}
        />
      </div>
      {error && (
        <p id={`${id}-error`} className="field-error" role="alert">
          {error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button button--small button--primary" disabled={isBusy || !text.trim()}>
          Save
        </button>
        <button type="button" className="button button--small button--quiet" disabled={isBusy} onClick={() => setText(null)}>
          Cancel
        </button>
        {profile.blurbSource === 'admin' && (
          <button
            type="button"
            className="button button--small button--quiet"
            disabled={isBusy}
            onClick={() => run(() => restoreBlurb(ticker, token), 'Back to the original description.')}
          >
            Use the original
          </button>
        )}
      </div>
    </form>
  );
}

export default BlurbEditor;
