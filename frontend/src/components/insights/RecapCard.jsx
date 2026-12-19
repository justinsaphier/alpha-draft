import { Link } from 'react-router';
import useLoaded from '../../hooks/useLoaded.js';
import { paths } from '../../routes/paths.js';
import { getRecaps } from '../../services/insightsService.js';
import { fmtPts } from '../../utils/points.js';
import '../../styles/insights.css';

// "The Nov 2026 recap is out" for the league home. It loads its own data and shows nothing until a
// month is scored, or to someone who may not read it.
function RecapCard({ leagueId, token }) {
  const { data } = useLoaded(`${leagueId}`, () => getRecaps(leagueId, token));
  const issue = data?.[0];
  if (!issue) return null;
  const [winner, ...shared] = issue.winners;
  return (
    <section className="panel insight-card">
      <div>
        <p className="eyebrow">The Alpha Draft Monthly</p>
        <h2 className="insight-card__title">The {issue.label} recap is out</h2>
        <p>
          <Link className="text-link insight-name" to={paths.team(leagueId, winner.id)}>
            {winner.name}
          </Link>
          {shared.length > 0 ? ` and ${shared.length} more shared the month on ` : ' won the month with '}
          {fmtPts(issue.points)}.
        </p>
      </div>
      <div className="insight-card__links">
        <Link className="button button--primary" to={paths.recap(leagueId, issue.month + 1)}>
          Read the recap
        </Link>
        <Link className="button" to={paths.powerRankings(leagueId)}>
          Power rankings
        </Link>
      </div>
    </section>
  );
}

export default RecapCard;
