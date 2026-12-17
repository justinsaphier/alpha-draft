import { useAuth } from '../../auth/useAuth.js';
import { isInvitePath, peekReturnTo } from '../../routes/returnTo.js';

// Says why the sign-in form is showing: the session ran out, or an invite is waiting.
function SessionNotice() {
  const { sessionExpired } = useAuth();
  if (sessionExpired) {
    return (
      <p className="notice auth-card__notice" role="alert">
        Your session expired. Sign in to continue.
      </p>
    );
  }
  if (isInvitePath(peekReturnTo())) {
    return (
      <p className="notice auth-card__notice" role="status">
        Sign in or create an account to accept your league invite.
      </p>
    );
  }
  return null;
}

export default SessionNotice;
