import { useEffect, useId, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import '../../styles/trades.css';

const FOCUSABLE = 'a[href], button:not([disabled]), input:not([disabled]), textarea:not([disabled])';

// Asks before something that can't be undone. onConfirm may return a promise: the dialog stays open
// and busy until it settles, and shows the message of one that fails. Escape and the backdrop close
// it, Tab stays inside, and focus goes back to the button that opened it.
function ConfirmDialog({ title, confirmLabel, cancelLabel = 'Not now', tone = 'primary', onConfirm, onClose, children }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const panelRef = useRef(null);
  const titleId = useId();
  const textId = useId();
  const closeRef = useRef(null);
  useEffect(() => {
    closeRef.current = busy ? () => {} : onClose;
  });

  useEffect(() => {
    const panel = panelRef.current;
    const opener = document.activeElement;
    const app = document.getElementById('root');
    app?.setAttribute('inert', '');
    document.body.classList.add('has-sheet');
    panel.focus();

    function onKeyDown(event) {
      if (event.key === 'Escape') {
        event.preventDefault();
        closeRef.current();
      } else if (event.key === 'Tab') {
        const items = Array.from(panel.querySelectorAll(FOCUSABLE));
        const at = items.indexOf(document.activeElement);
        if (items.length === 0) {
          event.preventDefault();
        } else if (event.shiftKey ? at <= 0 : at === -1 || at === items.length - 1) {
          event.preventDefault();
          items[event.shiftKey ? items.length - 1 : 0].focus();
        }
      }
    }
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('keydown', onKeyDown);
      app?.removeAttribute('inert');
      document.body.classList.remove('has-sheet');
      if (opener && document.contains(opener)) opener.focus();
    };
  }, []);

  async function confirm() {
    setBusy(true);
    setError(null);
    try {
      await onConfirm();
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  }

  return createPortal(
    <div className="confirm">
      <div className="confirm__backdrop" onClick={() => closeRef.current()} />
      <div
        ref={panelRef}
        className="confirm__panel"
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={textId}
        tabIndex={-1}
      >
        <h2 id={titleId} className="confirm__title">
          {title}
        </h2>
        <div id={textId} className="confirm__body">
          {children}
        </div>
        {error && (
          <p role="alert" className="notice notice--error">
            {error}
          </p>
        )}
        <div className="confirm__actions">
          <button type="button" className="button button--quiet" disabled={busy} onClick={onClose}>
            {cancelLabel}
          </button>
          <button
            type="button"
            className={`button ${tone === 'danger' ? 'button--danger-solid' : 'button--primary'}`}
            disabled={busy}
            onClick={confirm}
          >
            {busy ? 'Working…' : confirmLabel}
          </button>
        </div>
      </div>
    </div>,
    document.body,
  );
}

export default ConfirmDialog;
