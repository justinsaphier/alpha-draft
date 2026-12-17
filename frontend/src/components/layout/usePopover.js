import { useCallback, useEffect, useId, useRef, useState } from 'react';
import { useLocation } from 'react-router';

const FOCUSABLE = 'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), [tabindex]:not([tabindex="-1"])';

// The links and buttons inside a container that the keyboard can reach, in order.
export function focusablesIn(container) {
  return container ? Array.from(container.querySelectorAll(FOCUSABLE)) : [];
}

// Moves focus up or down a menu's items with the arrow keys (Home and End jump to the ends).
// Returns true when it handled the key.
export function moveFocusWithArrows(event, container) {
  const items = focusablesIn(container);
  if (items.length === 0) return false;
  const index = items.indexOf(document.activeElement);
  let next = null;
  if (event.key === 'ArrowDown') next = items[(index + 1) % items.length];
  else if (event.key === 'ArrowUp') next = items[(index - 1 + items.length) % items.length];
  else if (event.key === 'Home') next = items[0];
  else if (event.key === 'End') next = items[items.length - 1];
  if (!next) return false;
  event.preventDefault();
  next.focus();
  return true;
}

// Open-or-closed state for a small menu hanging off a button (the league switcher, the account
// menu), as an accessible disclosure: the button says whether it is expanded, Escape closes the
// menu and puts focus back on the button, a click outside closes it, and so does moving to
// another page. The arrow keys move through the menu's items.
export function usePopover() {
  const { key: locationKey } = useLocation();
  // The page the menu was opened on: following any link (another page) closes it by itself.
  const [openOn, setOpenOn] = useState(null);
  const isOpen = openOn !== null && openOn === locationKey;
  const rootRef = useRef(null);
  const buttonRef = useRef(null);
  const panelRef = useRef(null);
  const panelId = useId();

  const close = useCallback(({ returnFocus = false } = {}) => {
    setOpenOn(null);
    if (returnFocus) buttonRef.current?.focus();
  }, []);

  useEffect(() => {
    if (!isOpen) return undefined;
    function onPointerDown(event) {
      if (!rootRef.current?.contains(event.target)) setOpenOn(null);
    }
    function onKeyDown(event) {
      if (event.key === 'Escape') {
        setOpenOn(null);
        buttonRef.current?.focus();
      }
    }
    document.addEventListener('pointerdown', onPointerDown);
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('pointerdown', onPointerDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [isOpen]);

  const buttonProps = {
    ref: buttonRef,
    type: 'button',
    'aria-expanded': isOpen,
    'aria-controls': panelId,
    onClick: () => setOpenOn(isOpen ? null : locationKey),
    onKeyDown: (event) => {
      // Arrow down opens the menu and moves into it, as in a native select.
      if (event.key === 'ArrowDown') {
        event.preventDefault();
        setOpenOn(locationKey);
        requestAnimationFrame(() => focusablesIn(panelRef.current)[0]?.focus());
      }
    },
  };

  const panelProps = {
    ref: panelRef,
    id: panelId,
    onKeyDown: (event) => moveFocusWithArrows(event, panelRef.current),
  };

  return { isOpen, close, rootRef, buttonProps, panelProps };
}
