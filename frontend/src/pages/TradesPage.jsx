import ComingSoon from '../components/ui/ComingSoon.jsx';
import { paths } from '../routes/paths.js';

// /leagues/:leagueId/trades. Placeholder until the trade center is built (phase 2, trades workstream).
function TradesPage({ leagueId }) {
  return (
    <ComingSoon title="Trades" backTo={paths.leagueHome(leagueId)} backLabel="Back to the league">
      <p>Offer trades to other teams, and accept or reject the offers you get.</p>
    </ComingSoon>
  );
}

export default TradesPage;
