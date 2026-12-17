import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import '../../styles/ui.css';
import { ToastContext } from './context.js';

// How long each kind stays up. Errors stay longer, so there is time to read them.
const DURATIONS = { success: 5000, info: 6000, error: 9000 };
// Once this many are showing, the oldest makes way.
const MAX_VISIBLE = 4;

// Gives every page useToast() and draws the toasts: bottom right on a desktop, above the tab bar on a phone.
export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([]);
  // A copy kept outside React's batching, so show() can spot a repeat straight away.
  const listRef = useRef([]);
  const nextId = useRef(0);

  const update = useCallback((change) => {
    listRef.current = change(listRef.current);
    setToasts(listRef.current);
  }, []);

  const dismiss = useCallback((id) => update((list) => list.filter((toast) => toast.id !== id)), [update]);

  const show = useCallback(
    (tone, message, options = {}) => {
      // The same note twice (a double click, an effect run twice) shows once.
      const repeat = listRef.current.find((toast) => toast.tone === tone && toast.message === message);
      if (repeat) return repeat.id;
      nextId.current += 1;
      const toast = {
        id: nextId.current,
        tone,
        message,
        title: options.title ?? null,
        duration: options.duration ?? DURATIONS[tone],
        action: options.action ?? null,
      };
      update((list) => [...list, toast].slice(-MAX_VISIBLE));
      return toast.id;
    },
    [update],
  );

  const api = useMemo(
    () => ({
      success: (message, options) => show('success', message, options),
      error: (message, options) => show('error', message, options),
      info: (message, options) => show('info', message, options),
      dismiss,
    }),
    [show, dismiss],
  );

  return (
    <ToastContext.Provider value={api}>
      {children}
      <div className="toaster">
        {toasts.map((toast) => (
          <Toast key={toast.id} toast={toast} onDismiss={dismiss} />
        ))}
      </div>
    </ToastContext.Provider>
  );
}

const ICONS = {
  success: <path d="M4.5 8.5 7 11l4.5-5.5" />,
  error: <path d="M8 4.5v4.25M8 11.25v.25" />,
  info: <path d="M8 7.25v4.25M8 4.75V5" />,
};

// One toast. It closes itself after its duration, but waits while the pointer or focus is on it,
// so nobody loses a message they are reading.
function Toast({ toast, onDismiss }) {
  const [paused, setPaused] = useState(false);
  const { id, duration } = toast;

  useEffect(() => {
    if (paused || !duration) return undefined;
    const timer = setTimeout(() => onDismiss(id), duration);
    return () => clearTimeout(timer);
  }, [paused, duration, id, onDismiss]);

  return (
    <div
      className={`toast toast--${toast.tone}`}
      onMouseEnter={() => setPaused(true)}
      onMouseLeave={() => setPaused(false)}
      onFocus={() => setPaused(true)}
      onBlur={(event) => {
        if (!event.currentTarget.contains(event.relatedTarget)) setPaused(false);
      }}
    >
      <svg className="toast__icon" viewBox="0 0 16 16" width="16" height="16" aria-hidden="true">
        <circle cx="8" cy="8" r="7" />
        {ICONS[toast.tone]}
      </svg>
      <div className="toast__body" role={toast.tone === 'error' ? 'alert' : 'status'} aria-atomic="true">
        {toast.title && <p className="toast__title">{toast.title}</p>}
        <p className="toast__message">{toast.message}</p>
      </div>
      {toast.action && (
        <button
          type="button"
          className="toast__action"
          onClick={() => {
            toast.action.onClick?.();
            onDismiss(id);
          }}
        >
          {toast.action.label}
        </button>
      )}
      <button type="button" className="toast__close" aria-label="Dismiss" onClick={() => onDismiss(id)}>
        <svg viewBox="0 0 16 16" width="12" height="12" aria-hidden="true">
          <path d="M4 4l8 8M12 4l-8 8" />
        </svg>
      </button>
    </div>
  );
}
