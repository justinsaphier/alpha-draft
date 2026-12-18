// Where to send a player after they sign in: the page they were on when their session ran out, the
// page they opened while signed out, or an invite link. Kept for this tab only (sessionStorage), so
// it survives a refresh of the sign-in page but never leaks into another visit.
const KEY = 'alphaDraft.returnTo';

// Pages that make no sense to come back to.
const SKIP = ['/', '/reset-password', '/unsubscribe'];

// Only paths inside this app ("/leagues/3"), never "//evil.example" or a full URL.
function isSafe(path) {
  return typeof path === 'string' && path.startsWith('/') && !path.startsWith('//') && !path.includes('\\');
}

export function rememberReturnTo(path) {
  if (!isSafe(path) || SKIP.includes(path.split(/[?#]/)[0])) return;
  try {
    window.sessionStorage.setItem(KEY, path);
  } catch {
    // Storage blocked: the player lands on their home page instead.
  }
}

export function peekReturnTo() {
  try {
    const path = window.sessionStorage.getItem(KEY);
    return isSafe(path) ? path : null;
  } catch {
    return null;
  }
}

export function clearReturnTo() {
  try {
    window.sessionStorage.removeItem(KEY);
  } catch {
    // Nothing stored, nothing to clear.
  }
}

// True for an invite link, so the sign-in page can say why it is asking.
export function isInvitePath(path) {
  return typeof path === 'string' && path.startsWith('/join/');
}
