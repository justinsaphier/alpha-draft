import { useEffect } from 'react';
import { useLocation, useParams } from 'react-router';
import { useAuth } from '../auth/useAuth.js';
import AuthPanel from '../components/auth/AuthPanel.jsx';
import SessionNotice from '../components/auth/SessionNotice.jsx';
import ComingSoon from '../components/ui/ComingSoon.jsx';
import { paths } from '../routes/paths.js';
import { rememberReturnTo } from '../routes/returnTo.js';

// /join/:inviteCode. Placeholder until invite links are built (phase 2). It already works for a
// visitor who is signed out: they can sign up or sign in right here, and the link is remembered, so
// signing in anywhere else brings them back to it too.
function JoinLeaguePage() {
  const { inviteCode } = useParams();
  const { pathname } = useLocation();
  const { isSignedIn } = useAuth();

  useEffect(() => {
    if (!isSignedIn) rememberReturnTo(pathname);
  }, [isSignedIn, pathname]);

  if (!isSignedIn) {
    return (
      <div className="join">
        <section className="join__pitch">
          <p className="eyebrow">League invite</p>
          <h1>You’re invited to an Alpha Draft league</h1>
          <p className="muted">
            Draft six S&amp;P 500 stocks, call each one long or short every month, and race your friends up the
            standings. Create an account or sign in to accept; you’ll come straight back here.
          </p>
          <p className="muted small">
            Invite code <code className="code">{inviteCode}</code>
          </p>
        </section>
        <section className="auth-card" aria-label="Sign in to accept the invite">
          <SessionNotice />
          <AuthPanel initialMode="signUp" />
        </section>
      </div>
    );
  }

  return (
    <ComingSoon eyebrow="League invite" title="Joining by invite link" backTo={paths.leagues()} backLabel="Browse all leagues">
      <p>
        Invite links are nearly ready. Until then, find the league in the league list and ask to join; the
        commissioner accepts each request.
      </p>
      <p className="muted small">
        Invite code <code className="code">{inviteCode}</code>
      </p>
    </ComingSoon>
  );
}

export default JoinLeaguePage;
