import ComingSoon from '../components/ui/ComingSoon.jsx';
import { paths } from '../routes/paths.js';

// /leagues/:leagueId/transactions. Placeholder until the transaction log is built (phase 2, trades workstream).
function TransactionsPage({ leagueId }) {
  return (
    <ComingSoon title="Transactions" backTo={paths.leagueHome(leagueId)} backLabel="Back to the league">
      <p>Every trade, pickup and drop in the league.</p>
    </ComingSoon>
  );
}

export default TransactionsPage;
