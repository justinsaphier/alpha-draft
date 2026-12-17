import { Link } from 'react-router';
import { useAuth } from '../auth/useAuth.js';
import ComingSoon from '../components/ui/ComingSoon.jsx';
import { paths } from '../routes/paths.js';

// /leagues/new. Placeholder until anyone can start a league (phase 2). Today the site admin
// creates leagues in the admin console.
function CreateLeaguePage() {
  const { isAdmin } = useAuth();
  return (
    <ComingSoon
      eyebrow="New league"
      title="Start your own league"
      backTo={paths.leagues()}
      backLabel="Browse all leagues"
      actions={
        isAdmin && (
          <Link className="button button--primary" to={paths.admin()}>
            Create one in the admin console
          </Link>
        )
      }
    >
      <p>
        Soon you’ll be able to name a league, pick its size and season, and share an invite link with your
        friends. For now the site admin sets leagues up; you can ask to join any league that’s open for sign-ups.
      </p>
    </ComingSoon>
  );
}

export default CreateLeaguePage;
