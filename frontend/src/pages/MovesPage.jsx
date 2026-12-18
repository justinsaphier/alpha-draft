import ComingSoon from '../components/ui/ComingSoon.jsx';
import { paths } from '../routes/paths.js';

// /leagues/:leagueId/moves?add=<ticker>. Placeholder until add/drop is built (phase 2, trades workstream).
function MovesPage({ leagueId }) {
  return (
    <ComingSoon title="Add / drop" backTo={paths.leagueHome(leagueId)} backLabel="Back to the league">
      <p>Pick up an undrafted stock by dropping one from the same roster spot.</p>
    </ComingSoon>
  );
}

export default MovesPage;
