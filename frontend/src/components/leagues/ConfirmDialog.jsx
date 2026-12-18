import { useEffect, useId, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import '../../styles/leagues.css';
import { focusablesIn } from '../layout/usePopover.js';

// Asks before something that can't be undone. A modal dialog: focus moves to Cancel (or to the box to
// type in) and stays inside, Escape or a click outside cancels, and focus then goes back to the button
// that opened it. onConfirm may be async: the dialog stays open and busy meanwhile and shows the error
// if it fails; the caller closes it when it works.
//   typeToConfirm  text that must be typed exactly before the button works (for deleting)
function ConfirmDialog({ title, children, confirmLabel, danger = false, typeToConfirm, onConfirm, onCancel }) {
  const panelRef = useRef(null);
  const firstRef = useRef(null);
  const titleId = useId();
  const bodyId = useId();
  const [typed, setTyped] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const cancelRef = useRef(null);
  const mounted = useRef(true);
  useEffect(() => {
    cancelRef.current = () => {
      if (!busy) onCancel();
    };
  });

  useEffect(() => {
    mounted.current = true;
    const opener = document.activeElement;
    // The app lives in #root and the dialog outside it, so the page behind becomes unreachable.
    const app = document.getElementById('root');
    app?.setAttribute('inert', '');
    document.body.classList.add('has-sheet');
    firstRef.current?.focus();

    function onKeyDown(event) {
      if (event.key === 'Escape') {
        event.preventDefault();
        cancelRef.current();
        return;
      }
      if (event.key !== 'Tab') return;
      const items = focusablesIn(panelRef.current);
      const first = items[0];
      const last = items[items.length - 1];
      const inside = panelRef.current?.contains(document.activeElement);
      if (event.shiftKey && (!inside || document.activeElement === first)) {
        event.preventDefault();
        last?.focus();
      } else if (!event.shiftKey && (!inside || document.activeElement === last)) {
        event.preventDefault();
        first?.focus();
      }
    }
    document.addEventListener('keydown', onKeyDown);
    return () => {
      mounted.current = false;
      document.removeEventListener('keydown', onKeyDown);
      app?.removeAttribute('inert');
      document.body.classList.remove('has-sheet');
      // The button may be gone (its player was removed); then the page itself takes the focus.
      if (opener && document.contains(opener)) opener.focus();
      else document.getElementById('main')?.focus();
    };
  }, []);

  async function confirm(event) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await onConfirm(typed.trim());
    } catch (err) {
      if (mounted.current) setError(err.message);
    } finally {
      if (mounted.current) setBusy(false);
    }
  }

  const matches = !typeToConfirm || typed.trim() === typeToConfirm;
  return createPortal(
    <div className="lg-dialog">
      <div className="lg-dialog__backdrop" onClick={() => cancelRef.current()} />
      <form
        ref={panelRef}
        className="lg-dialog__panel"
        role="alertdialog"
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={bodyId}
        onSubmit={confirm}
      >
        <h2 id={titleId} className="lg-dialog__title">
          {title}
        </h2>
        <div id={bodyId} className="lg-dialog__body">
          {children}
        </div>
        {typeToConfirm && (
          <label className="lg-field">
            <span className="lg-field__label">
              Type <strong>{typeToConfirm}</strong> to confirm
            </span>
            <input ref={firstRef} value={typed} autoComplete="off" onChange={(event) => setTyped(event.target.value)} />
          </label>
        )}
        {error && (
          <p className="notice notice--error" role="alert">
            {error}
          </p>
        )}
        <div className="lg-dialog__actions">
          <button
            ref={typeToConfirm ? undefined : firstRef}
            type="button"
            className="button"
            disabled={busy}
            onClick={() => cancelRef.current()}
          >
            Cancel
          </button>
          <button
            type="submit"
            className={`button ${danger ? 'button--danger-solid' : 'button--primary'}`}
            disabled={busy || !matches}
          >
            {busy ? 'Working…' : confirmLabel}
          </button>
        </div>
      </form>
    </div>,
    document.body,
  );
}

export default ConfirmDialog;
