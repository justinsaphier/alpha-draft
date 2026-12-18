import ComingSoon from '../components/ui/ComingSoon.jsx';
import { paths } from '../routes/paths.js';

// /leagues/:leagueId/recap[/:month]. Placeholder until the monthly recap is built.
function RecapPage({ leagueId }) {
  return (
    <ComingSoon title="Monthly recap" backTo={paths.leagueHome(leagueId)} backLabel="Back to the league">
      <p>Each scored month's story: the winners, the best and worst calls, and how the league did against the market.</p>
    </ComingSoon>
  );
}

export default RecapPage;
