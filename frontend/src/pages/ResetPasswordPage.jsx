import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { useAuth } from '../auth/useAuth.js';
import ForgotPasswordForm from '../components/auth/ForgotPasswordForm.jsx';
import ResetPasswordForm from '../components/auth/ResetPasswordForm.jsx';
import { useToast } from '../components/toast/useToast.js';
import { paths } from '../routes/paths.js';
import '../styles/account.css';

// /reset-password?token=…: the page the emailed reset link opens (old links used /?reset=…, which
// redirects here). It sets the password and signs the player in. A link that no longer works turns into
// a form for a new one, so nobody has to find their way back.
function ResetPasswordPage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const toast = useToast();
  const { updateSession } = useAuth();
  const token = params.get('token');
  const [isBad, setIsBad] = useState(false);

  function finish(session) {
    if (session?.token) {
      updateSession(session);
      toast.success('Password changed. You’re signed in.');
    } else {
      toast.success('Password changed. Sign in with the new one.');
    }
    navigate(paths.home(), { replace: true });
  }

  const works = token && !isBad;
  return (
    <div className="narrow">
      {/* Keyed, so the new heading is announced when a link turns out to be no good. */}
      <section className="auth-card" key={works ? 'set' : 'ask'} aria-labelledby="reset-title">
        {works ? (
          <>
            <h1 id="reset-title" className="account-title">
              Choose a new password
            </h1>
            <ResetPasswordForm resetToken={token} onDone={finish} onBadLink={() => setIsBad(true)} />
          </>
        ) : (
          <>
            <h1 id="reset-title" className="account-title">
              {token ? 'This link no longer works' : 'This reset link is incomplete'}
            </h1>
            <p className="account-lead" role="alert">
              {token
                ? 'Reset links work once, for one hour. Your password has not changed.'
                : 'Part of the address is missing. Open the link from the email again, or ask for a new one.'}
            </p>
            <ForgotPasswordForm />
            <p className="account-form__note">
              <Link className="text-link" to={paths.home()}>
                Back to sign in
              </Link>
            </p>
          </>
        )}
      </section>
    </div>
  );
}

export default ResetPasswordPage;
