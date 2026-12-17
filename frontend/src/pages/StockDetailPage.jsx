import { useParams } from 'react-router';
import ComingSoon from '../components/ui/ComingSoon.jsx';
import { paths } from '../routes/paths.js';
import { useLeagueContext } from '../routes/useLeagueContext.js';

// /leagues/:leagueId/stocks/:ticker. Placeholder until stock pages are built (phase 2).
function StockDetailPage({ leagueId }) {
  const { ticker = '' } = useParams();
  const { league } = useLeagueContext();
  return (
    <ComingSoon
      eyebrow={league?.name ?? 'Stock'}
      title={ticker.toUpperCase()}
      backTo={paths.stocks(leagueId)}
      backLabel="Back to the stock pool"
    >
      <p>
        Stock pages are on the way: the price history, who drafted it, and how every team has called it, month by
        month.
      </p>
    </ComingSoon>
  );
}

export default StockDetailPage;
