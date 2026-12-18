import ComingSoon from '../components/ui/ComingSoon.jsx';
import { paths } from '../routes/paths.js';

// /leagues/:leagueId/power-rankings. Placeholder until power rankings is built.
function PowerRankingsPage({ leagueId }) {
  return (
    <ComingSoon title="Power rankings" backTo={paths.standings(leagueId)} backLabel="Back to the standings">
      <p>Who is really the best team: season points, recent form and how each team would do against every other team.</p>
    </ComingSoon>
  );
}

export default PowerRankingsPage;
