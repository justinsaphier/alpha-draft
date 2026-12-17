import { useEffect } from 'react';
import { Navigate, Outlet, useLocation, useNavigate } from 'react-router';
import { useAuth } from '../auth/useAuth.js';
import { paths } from './paths.js';
import { rememberReturnTo } from './returnTo.js';

// Pages behind sign-in. A signed-out visitor is sent to the sign-in page at "/". The page they
// asked for, or the one they were on when their session expired, is remembered, so signing in
// brings them straight back. Signing out on purpose remembers nothing.
export function RequireAuth() {
  const { isSignedIn, endedBy } = useAuth();
  const { pathname, search, hash } = useLocation();
  if (isSignedIn) {
    return <Outlet />;
  }
  return <SendToSignIn from={endedBy === 'manual' ? null : `${pathname}${search}${hash}`} />;
}

function SendToSignIn({ from }) {
  const navigate = useNavigate();
  useEffect(() => {
    if (from) rememberReturnTo(from);
    navigate(paths.home(), { replace: true });
  }, [from, navigate]);
  return null;
}

// Pages for the site admin only. Anyone else goes to their home page instead.
export function RequireAdmin() {
  const { isAdmin } = useAuth();
  return isAdmin ? <Outlet /> : <Navigate to={paths.home()} replace />;
}
