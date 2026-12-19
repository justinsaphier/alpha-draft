// How long to wait for a new page's heading (its code or data may still be loading).
const WAIT_FOR_HEADING_MS = 5000;

// Focuses the main heading of the page in <main id="main">, so a screen reader announces the new
// page. If the heading is not there yet, waits for it, but gives up as soon as the player clicks
// or types, so focus is never pulled away from what they are doing. Returns a cancel function.
export function focusPageHeading(main = document.getElementById('main')) {
  if (!main) return () => {};
  const tryFocus = () => {
    const heading = main.querySelector('h1') ?? main.querySelector('h2');
    if (!heading) return false;
    if (!heading.hasAttribute('tabindex')) heading.setAttribute('tabindex', '-1');
    heading.focus({ preventScroll: true });
    return true;
  };
  if (tryFocus()) return () => {};

  let stopped = false;
  const observer = new MutationObserver(() => {
    if (tryFocus()) stop();
  });
  const timer = setTimeout(() => stop(), WAIT_FOR_HEADING_MS);
  const onUserAction = () => stop();
  observer.observe(main, { childList: true, subtree: true });
  document.addEventListener('pointerdown', onUserAction, true);
  document.addEventListener('keydown', onUserAction, true);

  function stop() {
    if (stopped) return;
    stopped = true;
    observer.disconnect();
    clearTimeout(timer);
    document.removeEventListener('pointerdown', onUserAction, true);
    document.removeEventListener('keydown', onUserAction, true);
  }
  return stop;
}
