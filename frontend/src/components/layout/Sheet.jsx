import { useEffect, useId, useRef } from 'react';
import { createPortal } from 'react-dom';
import Icon from './Icon.jsx';
import { focusablesIn } from './usePopover.js';

// A panel that slides up from the bottom of a phone screen, as a modal dialog: focus moves into it
// and stays there, Escape or a tap on the backdrop closes it, the page behind can't be scrolled or
// reached, and focus goes back to the button that opened it (returnFocusTo, a ref).
function Sheet({ title, onClose, returnFocusTo, children }) {
  const panelRef = useRef(null);
  const titleId = useId();
  const onCloseRef = useRef(onClose);
  useEffect(() => {
    onCloseRef.current = onClose;
  });

  useEffect(() => {
    const panel = panelRef.current;
    const opener = returnFocusTo?.current ?? document.activeElement;
    // The app lives in #root and the sheet outside it, so the whole page behind becomes unreachable.
    const app = document.getElementById('root');
    app?.setAttribute('inert', '');
    document.body.classList.add('has-sheet');
    panel?.focus();

    function onKeyDown(event) {
      if (event.key === 'Escape') {
        event.preventDefault();
        onCloseRef.current();
        return;
      }
      if (event.key !== 'Tab') return;
      const items = focusablesIn(panel);
      if (items.length === 0) return;
      const first = items[0];
      const last = items[items.length - 1];
      const inside = panel.contains(document.activeElement) && document.activeElement !== panel;
      if (event.shiftKey && (!inside || document.activeElement === first)) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && (!inside || document.activeElement === last)) {
        event.preventDefault();
        first.focus();
      }
    }
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('keydown', onKeyDown);
      app?.removeAttribute('inert');
      document.body.classList.remove('has-sheet');
      if (opener && document.contains(opener)) opener.focus();
    };
  }, [returnFocusTo]);

  return createPortal(
    <div className="sheet">
      <div className="sheet__backdrop" onClick={() => onCloseRef.current()} />
      <div ref={panelRef} className="sheet__panel" role="dialog" aria-modal="true" aria-labelledby={titleId} tabIndex={-1}>
        <div className="sheet__head">
          <h2 id={titleId} className="sheet__title">
            {title}
          </h2>
          <button type="button" className="sheet__close" aria-label="Close" onClick={() => onCloseRef.current()}>
            <Icon name="close" />
          </button>
        </div>
        <div className="sheet__body">{children}</div>
      </div>
    </div>,
    document.body,
  );
}

export default Sheet;
