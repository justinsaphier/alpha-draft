import { Link, useNavigate, useSearchParams } from 'react-router';
import ResetPasswordForm from '../components/auth/ResetPasswordForm.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import { paths } from '../routes/paths.js';

// /reset-password?token=…: the page the emailed reset link opens (old links used /?reset=…, which
// redirects here).
function ResetPasswordPage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const token = params.get('token');

  if (!token) {
    return (
      <EmptyState
        as="h1"
        title="This reset link is incomplete"
        action={
          <Link className="button button--primary" to={paths.home()}>
            Ask for a new link
          </Link>
        }
      >
        Open the link from the email again, or ask for a new one from the sign-in page.
      </EmptyState>
    );
  }
  return (
    <div className="narrow">
      <ResetPasswordForm resetToken={token} onDone={() => navigate(paths.home(), { replace: true })} />
    </div>
  );
}

export default ResetPasswordPage;
