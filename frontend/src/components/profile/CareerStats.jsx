import { fmtPts } from '../../utils/points.js';

const ORDINALS = { one: 'st', two: 'nd', few: 'rd', other: 'th' };
const rules = new Intl.PluralRules('en-US', { type: 'ordinal' });
const ordinal = (n) => `${n}${ORDINALS[rules.select(n)]}`;

// Four numbers over every season the player has been in. Nothing to show from an older backend.
function CareerStats({ career }) {
  if (!career) return null;
  const { leaguesPlayed, championships, bestFinish, bestFinishTeams, totalPoints } = career;
  const stats = [
    { label: 'Leagues played', value: leaguesPlayed },
    { label: 'Championships', value: championships },
    {
      label: 'Best finish',
      value: bestFinish == null ? '—' : ordinal(bestFinish),
      hint: bestFinish == null ? (leaguesPlayed > 0 ? 'season under way' : null) : `of ${bestFinishTeams}`,
    },
    {
      label: 'Career points',
      value: leaguesPlayed > 0 ? fmtPts(totalPoints) : '—',
      tone: leaguesPlayed === 0 || totalPoints === 0 ? '' : totalPoints > 0 ? ' pos' : ' neg',
    },
  ];
  return (
    <dl className="career" aria-label="Career">
      {stats.map(({ label, value, hint, tone = '' }) => (
        <div key={label}>
          <dt className="stat__label">{label}</dt>
          <dd className={`stat__value${tone}`}>
            {value}
            {hint && <span className="stat__hint">{hint}</span>}
          </dd>
        </div>
      ))}
    </dl>
  );
}

export default CareerStats;
