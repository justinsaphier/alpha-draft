import ComingSoon from '../components/ui/ComingSoon.jsx';
import { paths } from '../routes/paths.js';

// /leagues/:leagueId/trades/new?with=<teamId>. Placeholder until the trade offer form is built (phase 2, trades workstream).
function ProposeTradePage({ leagueId }) {
  return (
    <ComingSoon title="Propose a trade" backTo={paths.leagueHome(leagueId)} backLabel="Back to the league">
      <p>Pick the stocks to swap with another team, same roster spot for same roster spot.</p>
    </ComingSoon>
  );
}

export default ProposeTradePage;
